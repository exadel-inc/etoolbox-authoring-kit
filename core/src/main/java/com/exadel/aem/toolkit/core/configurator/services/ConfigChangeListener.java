/*
 * Licensed under the Apache License, Version 2.0 (the "License").
 * You may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.exadel.aem.toolkit.core.configurator.services;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Dictionary;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.jcr.Session;

import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.LoginException;
import org.apache.sling.api.resource.PersistenceException;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.resource.observation.ExternalResourceChangeListener;
import org.apache.sling.api.resource.observation.ResourceChange;
import org.apache.sling.api.resource.observation.ResourceChangeListener;
import org.apache.sling.settings.SlingSettingsService;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;
import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.exadel.aem.toolkit.core.CoreConstants;
import com.exadel.aem.toolkit.core.configurator.ConfiguratorConstants;
import com.exadel.aem.toolkit.core.utils.ResolverUtil;
import com.exadel.aem.toolkit.core.utils.ValueMapUtil;

/**
 * Listens to changes in the repository under the specified root and updates OSGi configurations accordingly
 * <p><u>Note</u>: This class is not a part of the public API and is subject to change. Do not use it in your own
 * code</p>
 */
@Component(
    service = ConfigChangeListener.class,
    immediate = true
)
@Designate(ocd = ConfigChangeListenerConfiguration.class)
public class ConfigChangeListener implements ResourceChangeListener, ExternalResourceChangeListener {

    private static final Logger LOG = LoggerFactory.getLogger(ConfigChangeListener.class);

    private static final int ASYNC_THREAD_COUNT = 5;
    private static final long TERMINATION_TIMEOUT = 1000L;

    private static final String UPDATABLE_CONFIG_TOKEN = "?";

    /* -----------
       Injectables
       ----------- */

    @Reference
    private transient ConfigurationAdmin configurationAdmin;

    @Reference
    private transient ResourceResolverFactory resourceResolverFactory;

    @Reference
    private transient SlingSettingsService slingSettingsService;

    /* --------------------
       Service registration
       -------------------- */

    private volatile ServiceRegistration<ResourceChangeListener> registration;

    /* --------------------
       Configuration values
       -------------------- */

    private volatile int resolveRetryCount;

    private volatile long resolveRetryDelay;

    /* ----------------
       Async processing
       ---------------- */

    // Used for asynchronous processing of resource change events. Kept separate from delayScheduler to avoid thread-starvation
    private volatile ScheduledExecutorService asyncExecutionScheduler;

    // Used for timing retry delays in resolveWithRetry. Kept separate from asyncExecutor to avoid thread-starvation
    private volatile ScheduledExecutorService delayScheduler;

    /* --------------------
       Startup and shutdown
       -------------------- */

    /**
     * Initializes the instance, reading existing configurations from the repository
     * @param context Bundle context to use for registering the resource change listener
     * @param config  Configuration instance
     */
    @Activate
    void activate(BundleContext context, ConfigChangeListenerConfiguration config) {
        LOG.info("Configuration change listener is {}", config.enabled() ? "enabled" : "disabled");
        resolveRetryCount = Math.max(0, config.resolveRetryCount());
        resolveRetryDelay = Math.max(0L, config.resolveRetryDelay());
        try (ResourceResolver resolver = ResolverUtil.newResolver(resourceResolverFactory)) {
            if (ArrayUtils.isNotEmpty(config.cleanUp())) {
                activateWithCleanUp(resolver, config.cleanUp());
            }
            if (config.enabled()) {
                activateWithUpdating(resolver);
            }
        } catch (LoginException | PersistenceException e) {
            LOG.error("Failed to initialize configurations", e);
        }
        if (!config.enabled()) {
            return;
        }
        asyncExecutionScheduler = Executors.newScheduledThreadPool(ASYNC_THREAD_COUNT);
        delayScheduler = Executors.newSingleThreadScheduledExecutor();
        Dictionary<String, Object> properties = new Hashtable<>();
        properties.put(ResourceChangeListener.PATHS, new String[]{ConfiguratorConstants.ROOT_PATH});
        properties.put(ResourceChangeListener.CHANGES, new String[]{"ADDED", "CHANGED", "REMOVED"});
        registration = context.registerService(ResourceChangeListener.class, this, properties);
    }

    /**
     * Called from {@link ConfigChangeListener#activate(BundleContext, ConfigChangeListenerConfiguration)} to clean up
     * specified configurations and their backups, if any, and reset the corresponding OSGi configurations to their
     * backed-up state
     * @param resolver Resource resolver to use
     * @param pids     Array of configuration PIDs to clean up
     * @throws PersistenceException If an error occurs during resource deletion
     */
    private void activateWithCleanUp(ResourceResolver resolver, String[] pids) throws PersistenceException {
        List<String> cleanedPids = new ArrayList<>();
        for (String pid : pids) {
            if (StringUtils.isBlank(pid)) {
                LOG.debug("Skipping blank configuration PID");
                continue;
            }
            LOG.info("Cleaning up user-defined configuration {}", pid);
            String configPath = ConfiguratorConstants.ROOT_PATH + CoreConstants.SEPARATOR_SLASH + pid;
            Resource configResource = resolver.getResource(configPath);
            if (configResource != null) {
                resolver.delete(configResource);
                cleanedPids.add(pid);
            } else {
                LOG.warn("User-defined configuration {} not found", pid);
            }
        }
        if (resolver.hasChanges()) {
            resolver.commit();
        }
        for (String pid : cleanedPids) {
            resetConfiguration(pid);
        }
    }

    /**
     * Called from {@link ConfigChangeListener#activate(BundleContext, ConfigChangeListenerConfiguration)} to read
     * existing configurations from the repository and update OSGi configurations accordingly
     * @param resolver Resource resolver to use
     */
    private void activateWithUpdating(ResourceResolver resolver) {
        Resource configRoot = resolver.getResource(ConfiguratorConstants.ROOT_PATH);
        if (configRoot == null) {
            LOG.error("Configuration root not found");
            return;
        }
        for (Resource resource : configRoot.getChildren()) {
            Resource dataNode = resource.getChild(ConfiguratorConstants.NN_DATA);
            if (dataNode == null) {
                LOG.debug("Configuration {} has no data node", resource.getPath());
                continue;
            }
            updateConfiguration(dataNode);
        }
    }

    /**
     * Cleans up the instance, unregistering the resource change listener if it was registered previously
     */
    @Deactivate
    @SuppressWarnings("ResultOfMethodCallIgnored")
    private void deactivate() {
        LOG.info("Configuration change listener is shutting down");
        if (registration != null) {
            registration.unregister();
        }
        try {
            if (asyncExecutionScheduler != null) {
                asyncExecutionScheduler.shutdownNow();
                asyncExecutionScheduler.awaitTermination(TERMINATION_TIMEOUT, TimeUnit.MILLISECONDS);
            }
            if (delayScheduler != null) {
                delayScheduler.shutdownNow();
                delayScheduler.awaitTermination(TERMINATION_TIMEOUT, TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException e) {
            LOG.debug("Interrupted while waiting for async tasks to finish during shutdown", e);
            Thread.currentThread().interrupt();
        }
        registration = null;
        asyncExecutionScheduler = null;
        delayScheduler = null;
        resolveRetryCount = 0;
        resolveRetryDelay = 0L;
    }

    /* -------------
       Changes logic
       ------------- */

    /**
     * Determines whether this listener is currently enabled
     * @return True or false
     */
    public boolean isEnabled() {
        return registration != null;
    }

    /**
     * Handles resource change events
     * @param list List of resource changes to process
     */
    @Override
    public void onChange(List<ResourceChange> list) {
        Set<String> configsToReset = new HashSet<>();
        Set<String> configsToUpdate = new HashSet<>();
        LOG.debug("Received {} resource change(s)", list.size());
        for (ResourceChange change : list) {
            boolean isRelevant = false;
            boolean isDataNode = StringUtils.endsWith(change.getPath(), ConfiguratorConstants.SUFFIX_SLASH_DATA);
            boolean isPublish = !isAuthorInstance();
            // In an author instance, we ignore a change outside a data subnode, because this could be a replication
            // timestamp, etc. However, in a publisher, there is no authoring, so any change must be treated
            // (e.g. when a partial publications is swapped for a complete publication, it comes down to removing the
            // {@code eak.lastPublicationProperties} property)
            if (
                (change.getType() == ResourceChange.ChangeType.ADDED
                    || change.getType() == ResourceChange.ChangeType.CHANGED)
                    && (isDataNode || isPublish)
            ) {
                configsToUpdate.add(StringUtils.appendIfMissing(change.getPath(), ConfiguratorConstants.SUFFIX_SLASH_DATA));
                isRelevant = true;

            } else if (change.getType() == ResourceChange.ChangeType.REMOVED
                && !ConfiguratorConstants.ROOT_PATH.equals(change.getPath())) {

                configsToReset.add(change.getPath());
                isRelevant = true;
            }
            LOG.debug("{} at {}{}", change.getType(), change.getPath(), isRelevant ? " (processable)" : " (ignored)");
        }
        if (configsToReset.isEmpty() && configsToUpdate.isEmpty()) {
            return;
        }
        ScheduledExecutorService scheduler = asyncExecutionScheduler;
        if (scheduler == null || scheduler.isShutdown()) {
            LOG.debug("Ignoring configuration change event: listener is not active");
            return;
        }
        try {
            scheduler.submit(() -> {
                try (ResourceResolver resolver = ResolverUtil.newResolver(resourceResolverFactory)) {
                    resolver.refresh();
                    for (String path : configsToUpdate) {
                        Resource resource = resolveWithRetry(resolver, path);
                        if (resource == null) {
                            LOG.warn(
                                "Resource at {} could not be resolved after {} attempt(s) following a change event",
                                path,
                                resolveRetryCount);
                            configsToReset.add(path);
                        } else {
                            updateConfiguration(resource);
                        }
                    }
                    for (String path : configsToReset) {
                        resetConfiguration(extractPid(path));
                    }
                    if (resolver.hasChanges()) {
                        resolver.commit();
                    }
                } catch (LoginException | PersistenceException e) {
                    LOG.error("Failed to process configuration changes", e);
                }
            });
        } catch (RejectedExecutionException e) {
            LOG.debug("Ignoring configuration change event: scheduler has been shut down");
        }
    }

    /* -------------------
       Configuration logic
       ------------------- */

    /**
     * Retrieves an OSGi configuration by its identifier
     * @param pid Configuration identifier
     * @return The configuration instance, or null if it cannot be retrieved
     */
    private Configuration readConfiguration(String pid) {
        try {
            return configurationAdmin.getConfiguration(pid, null);
        } catch (Exception e) {
            LOG.error("Could not retrieve configuration for {}", pid, e);
        }
        return null;
    }

    /**
     * Resets the configuration identified by the specified identifier to its last backed-up state, if any
     * @param pid Configuration identifier
     */
    private void resetConfiguration(String pid) {
        LOG.info("Resetting configuration {}", pid);
        Configuration configuration = readConfiguration(pid);
        if (configuration == null) {
            return;
        }
        Dictionary<String, Object> backup = ConfigDataUtil.getBackup(configuration);
        boolean shouldSkip = backup.isEmpty();
        if (shouldSkip) {
            // If there is not any backup, even consisting of the only "remove" marker, it means that the configuration
            // has never been modified, or else has already been reset, so there is nothing to do
            return;
        }
        boolean shouldErase = backup.size() == 1
            && Session.ACTION_REMOVE.equals(backup.get(ConfiguratorConstants.SUFFIX_BACKUP));
        if (shouldErase) {
            backup = new Hashtable<>(Collections.emptyMap());
        }
        try {
            configuration.update(backup);
        } catch (Exception e) {
            LOG.error("Could not reset configuration {}", pid, e);
        }
    }

    /**
     * Updates the configuration corresponding to the specified resource
     * @param resource The resource representing the configuration
     */
    private void updateConfiguration(Resource resource) {
        String pid = extractPid(resource);
        Map<String, Object> dataValues = ConfigDataUtil.normalize(resource.getValueMap());
        LOG.info("Updating configuration {} to match user settings", pid);
        Configuration configuration = readConfiguration(pid);
        if (configuration == null) {
            return;
        }
        String[] selectedProperties = isAuthorInstance() ? null : extractSelectedProperties(resource);
        if (ConfigDataUtil.containsAll(
            configuration.getProperties(),
            ValueMapUtil.filter(dataValues, selectedProperties))) {
            LOG.debug("Configuration {} is up to date with user settings", pid);
            return;
        }
        Dictionary<String, ?> embeddedBackup = ConfigDataUtil.getBackup(configuration);
        if (embeddedBackup.isEmpty()) {
            embeddedBackup = ConfigDataUtil.getData(configuration);
            if (embeddedBackup.isEmpty()) {
                // There is not a "real" configuration other than default values. When doing a reset, we will need to
                // erase the properties of a current configuration to bring back the defaults
                embeddedBackup = new Hashtable<>(
                    Collections.singletonMap(
                        ConfiguratorConstants.SUFFIX_BACKUP,
                        Session.ACTION_REMOVE)
                );
            }
        }
        try {
            updateConfiguration(configuration, resource, dataValues, embeddedBackup);
        } catch (Exception e) {
            LOG.error("Could not update configuration {}", configuration.getPid(), e);
        }
    }

    /**
     * Updates the configuration using the properties of the specified resource and embedding a backup of the current
     * configuration state
     * @param configuration The configuration to update
     * @param dataResource  A non-null {@link Resource} that contains the update data
     * @param dataValues    A non-null {@code Map} of normalized properties
     * @param backup        The backup copy of the configuration, if any
     * @throws Exception If the configuration cannot be updated
     */
    private void updateConfiguration(
        Configuration configuration,
        Resource dataResource,
        Map<String, Object> dataValues,
        Dictionary<String, ?> backup) throws Exception {

        boolean isForeignConfig = !extractPid(dataResource).startsWith(CoreConstants.ROOT_PACKAGE);
        String originalBundleLocation = null;
        try {
            originalBundleLocation = configuration.getBundleLocation();
            if (
                StringUtils.isNotEmpty(originalBundleLocation)
                    && isForeignConfig
                    && !originalBundleLocation.startsWith(UPDATABLE_CONFIG_TOKEN)
            ) {
                configuration.setBundleLocation(UPDATABLE_CONFIG_TOKEN + originalBundleLocation);
            }
        } catch (UnsupportedOperationException e) {
            // Ignored for the sake of using with wcm.io mocks
        }
        Dictionary<String, Object> updateValues = ConfigDataUtil.getData(configuration);
        String[] selectedProperties = isAuthorInstance() ? null : extractSelectedProperties(dataResource);
        ValueMapUtil
            .filter(
                ValueMapUtil.excludeSystemProperties(dataValues),
                selectedProperties)
            .forEach(updateValues::put);
        if (!backup.isEmpty()) {
            Enumeration<String> keys = backup.keys();
            while (keys.hasMoreElements()) {
                String key = keys.nextElement();
                updateValues.put(StringUtils.appendIfMissing(key, ConfiguratorConstants.SUFFIX_BACKUP), backup.get(key));
            }
        }
        configuration.update(updateValues);
        try {
            if (!StringUtils.equals(originalBundleLocation, configuration.getBundleLocation())) {
                configuration.setBundleLocation(originalBundleLocation);
            }
        } catch (UnsupportedOperationException e) {
            // Ignored for the sake of using with wcm.io mocks
        }
    }

    /* ---------------
       Utility methods
       --------------- */

    /**
     * Resolves a {@link Resource} at the given path with retry. The delay between retries is handled by scheduling a
     * no-op task on {@link #delayScheduler} and blocking on its future, so the calling thread parks instead of sleeping
     * and can be interrupted cleanly
     * @param resolver A non-null resolver to use for path lookup
     * @param path     Absolute JCR path of the resource
     * @return The resolved {@link Resource}, or {@code null} if it remains unresolvable after all retries
     */
    private Resource resolveWithRetry(ResourceResolver resolver, String path) {
        Resource resource = resolver.getResource(path);
        for (int attempt = 1; attempt < resolveRetryCount && resource == null; attempt++) {
            LOG.debug(
                "Resource at {} not visible yet (attempt {}/{}); waiting {}ms before retry",
                path, attempt + 1, resolveRetryCount, resolveRetryDelay);
            if (resolveRetryDelay > 0) {
                ScheduledExecutorService delay = delayScheduler;
                if (delay == null || delay.isShutdown()) {
                    LOG.debug("Delay scheduler is no longer available; aborting retry for {}", path);
                    return null;
                }
                try {
                    delay.schedule(() -> {}, resolveRetryDelay, TimeUnit.MILLISECONDS).get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    LOG.warn("Interrupted while waiting to retry resource resolution at {}", path);
                    return null;
                } catch (ExecutionException | RejectedExecutionException e) {
                    LOG.debug("Delay scheduling failed during shutdown; aborting retry for {}", path);
                    return null;
                }
            }
            resolver.refresh();
            resource = resolver.getResource(path);
        }
        return resource;
    }

    /**
     * Determines whether the current Sling instance is an author instance
     * @return True or false
     */
    private boolean isAuthorInstance() {
        return slingSettingsService == null || slingSettingsService.getRunModes().contains("author");
    }

    /**
     * Extracts the configuration PID from the specified resource
     * @param resource The resource representing the configuration
     * @return String value
     */
    private static String extractPid(Resource resource) {
        return ConfiguratorConstants.NN_DATA.equals(resource.getName())
            ? Objects.requireNonNull(resource.getParent()).getName()
            : resource.getName();
    }

    /**
     * Extracts the configuration PID from the specified resource path
     * @param path The path to the resource representing the configuration
     * @return String value
     */
    private static String extractPid(String path) {
        String configRootPath = StringUtils.removeEnd(
            path,
            ConfiguratorConstants.SUFFIX_SLASH_DATA);
        return StringUtils.substringAfterLast(configRootPath, CoreConstants.SEPARATOR_SLASH);
    }

    /**
     * Extracts the selected properties from the specified resource
     * @param resource The resource representing the configuration
     * @return String array
     */
    private static String[] extractSelectedProperties(Resource resource) {
        ValueMap valueMap = ConfiguratorConstants.NN_DATA.equals(resource.getName())
            ? Objects.requireNonNull(resource.getParent()).getValueMap()
            : resource.getValueMap();
        return valueMap.get(ConfiguratorConstants.PN_REPLICATION_PROPS, String[].class);
    }
}
