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

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.jcr.InvalidItemStateException;

import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.ModifiableValueMap;
import org.apache.sling.api.resource.PersistenceException;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.exadel.aem.toolkit.core.configurator.ConfiguratorConstants;

/**
 * Tracks and updates the Configurator apply request and last-applied metadata on configuration nodes
 */
class ConfigApplyHelper {

    private static final Logger LOG = LoggerFactory.getLogger(ConfigApplyHelper.class);

    private static final Object NO_LAST_APPLIED = new Object();

    private static final List<String> APPLY_PROPERTIES = Arrays.asList(
        ConfiguratorConstants.PN_APPLY,
        ConfiguratorConstants.PN_APPLY_ALIAS);

    // Used for remembering the last eak.lastApplied value per configuration node to ignore own metadata events
    private final Map<String, Object> rememberedLastApplied = new ConcurrentHashMap<>();

    /* -----------------
       Token bookkeeping
       ----------------- */

    /**
     * Forgets the remembered {@code eak.lastApplied} value for the specified configuration node
     * @param configPath Absolute path of the configuration node
     */
    void clear(String configPath) {
        rememberedLastApplied.remove(configPath);
    }

    /**
     * Forgets all remembered {@code eak.lastApplied} values
     */
    void clear() {
        rememberedLastApplied.clear();
    }

    /**
     * Checks whether the specified configuration properties contain an apply request
     * @param valueMap The configuration node properties
     * @return True or false
     */
    boolean isApplyRequested(ValueMap valueMap) {
        for (String property : APPLY_PROPERTIES) {
            Object value = valueMap.get(property);
            if (value instanceof Boolean && (Boolean) value) {
                return true;
            }
            if (value instanceof String && Boolean.TRUE.toString().equalsIgnoreCase((String) value)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Determines whether the current last-applied value at the specified configuration is unknown to this instance
     * @param configPath Absolute path of the configuration node
     * @param valueMap   The configuration node properties
     * @return True or false
     */
    boolean isTimestampChanged(String configPath, ValueMap valueMap) {
        if (!rememberedLastApplied.containsKey(configPath)) {
            return true;
        }
        Object currentLastApplied = valueMap.getOrDefault(
            ConfiguratorConstants.PN_LAST_APPLIED,
            NO_LAST_APPLIED);
        return !ConfigDataUtil.valuesEqual(rememberedLastApplied.get(configPath), currentLastApplied);
    }

    /**
     * Determines whether the remembered last-applied value for the specified configuration node is missing
     * @param configPath Absolute path of the configuration node
     * @return True or false
     */
    boolean isTimestampMissing(String configPath) {
        return NO_LAST_APPLIED.equals(rememberedLastApplied.getOrDefault(configPath, NO_LAST_APPLIED));
    }

    /**
     * Remembers the current {@code eak.lastApplied} value for the specified configuration node
     * @param configPath Absolute path of the configuration node
     * @param valueMap   The configuration node properties
     */
    void remember(String configPath, ValueMap valueMap) {
        rememberedLastApplied.put(
            configPath,
            valueMap.getOrDefault(ConfiguratorConstants.PN_LAST_APPLIED, NO_LAST_APPLIED));
    }

    /* -------------
       Token writing
       ------------- */

    /**
     * Writes the outcome of an apply operation to the specified configuration resource without committing
     * @param configResource A non-null resource representing the configuration node
     * @param success        Whether the configuration update succeeded
     * @return True if the metadata was modified, false otherwise
     */
    boolean storeResult(Resource configResource, boolean success) {
        ModifiableValueMap valueMap = resolveModifiableValueMap(configResource);
        return valueMap != null && storeResult(valueMap, configResource.getPath(), success);
    }

    /**
     * Writes the outcome of an apply operation to the configuration node and commits the changes
     * @param configResource A non-null resource representing the configuration node
     * @param initialState   Snapshot of the configuration node before applying
     * @param success        Whether the configuration update succeeded
     */
    void storeResult(
        Resource configResource,
        Map<String, Object> initialState,
        boolean success) {

        String configPath = configResource.getPath();
        ResourceResolver resolver = configResource.getResourceResolver();
        ModifiableValueMap valueMap = resolveModifiableValueMap(resolver, configPath, initialState);
        if (valueMap == null) {
            return;
        }
        storeResult(valueMap, configPath, success);
        try {
            resolver.commit();
        } catch (PersistenceException e) {
            logCommitFailure(configPath, e);
            Object previousLastApplied = initialState.getOrDefault(
                ConfiguratorConstants.PN_LAST_APPLIED,
                NO_LAST_APPLIED);
            rememberedLastApplied.put(configPath, previousLastApplied);
            resolver.refresh();
        }
    }

    /**
     * Writes the apply outcome to the specified modifiable value map
     * @param valueMap   A non-null modifiable value map
     * @param configPath Absolute path of the configuration node
     * @param success    Whether the configuration update succeeded
     * @return True if the metadata was modified, false otherwise
     */
    private boolean storeResult(ModifiableValueMap valueMap, String configPath, boolean success) {
        boolean modified = deleteResult(valueMap);
        if (success) {
            Calendar now = Calendar.getInstance();
            valueMap.put(ConfiguratorConstants.PN_LAST_APPLIED, now);
            rememberedLastApplied.put(configPath, now);
            return true;
        }
        if (valueMap.remove(ConfiguratorConstants.PN_LAST_APPLIED) != null) {
            modified = true;
        }
        rememberedLastApplied.put(configPath, NO_LAST_APPLIED);
        return modified;
    }

    /* --------------
       Token deletion
       -------------- */

    /**
     * Deletes the apply request properties from the specified configuration node and commits the changes
     * @param configResource A non-null resource representing the configuration node
     */
    static void deleteResultAndCommit(Resource configResource) {
        if (!deleteResult(configResource)) {
            return;
        }
        ResourceResolver resolver = configResource.getResourceResolver();
        try {
            resolver.commit();
        } catch (PersistenceException e) {
            logCommitFailure(configResource.getPath(), e);
            resolver.refresh();
        }
    }

    /**
     * Deletes the apply request properties from the specified configuration resource without committing
     * @param configResource A non-null resource representing the configuration node
     * @return True if at least one property was removed, false otherwise
     */
    static boolean deleteResult(Resource configResource) {
        ModifiableValueMap valueMap = resolveModifiableValueMap(configResource);
        return valueMap != null && deleteResult(valueMap);
    }

    /**
     * Removes the apply request properties from the specified value map
     * @param valueMap A non-null modifiable value map
     * @return True if at least one property was removed, false otherwise
     */
    private static boolean deleteResult(ModifiableValueMap valueMap) {
        boolean removed = valueMap.remove(ConfiguratorConstants.PN_APPLY) != null;
        removed |= valueMap.remove(ConfiguratorConstants.PN_APPLY_ALIAS) != null;
        return removed;
    }

    /* ---------------
       Utility methods
       --------------- */

    /**
     * Logs a failed commit of the apply result according to whether it was caused by a concurrent change
     * @param configPath Absolute path of the configuration node
     * @param exception  The persistence exception
     */
    private static void logCommitFailure(String configPath, PersistenceException exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof InvalidItemStateException
                || StringUtils.containsIgnoreCase(cause.getMessage(), "conflict")) {
                LOG.debug("Could not commit apply result for {}; another instance was first", configPath);
                return;
            }
            cause = cause.getCause();
        }
        LOG.error("Could not commit apply result for {}", configPath, exception);
    }

    /**
     * Gets a modifiable value map for the specified configuration node
     * @param configResource A non-null resource representing the configuration node
     * @return A non-null modifiable value map, or {@code null} if the node is not modifiable
     */
    private static ModifiableValueMap resolveModifiableValueMap(Resource configResource) {
        ModifiableValueMap valueMap = configResource.adaptTo(ModifiableValueMap.class);
        if (valueMap == null) {
            LOG.warn("Configuration node {} is not modifiable", configResource.getPath());
        }
        return valueMap;
    }

    /**
     * Resolves a modifiable value map for the specified configuration node after checking that the node has not changed
     * @param resolver     A non-null resolver to use
     * @param configPath   Absolute path of the configuration node
     * @param initialState Snapshot of the configuration node before the operation
     * @return A non-null modifiable value map, or {@code null} if the node cannot be updated
     */
    private static ModifiableValueMap resolveModifiableValueMap(
        ResourceResolver resolver,
        String configPath,
        Map<String, Object> initialState) {

        resolver.refresh();
        Resource configResource = resolver.getResource(configPath);
        if (configResource == null) {
            LOG.debug("Configuration {} is gone; changes are not written", configPath);
            return null;
        }
        if (!ConfigDataUtil.mapsEqual(initialState, ConfigDataUtil.getSnapshot(configResource))) {
            LOG.debug("Configuration {} changed after it was read; changes are not written", configPath);
            return null;
        }
        return resolveModifiableValueMap(configResource);
    }
}
