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
package com.exadel.aem.toolkit.core.utils;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.LoginException;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.api.scripting.SlingBindings;
import org.apache.sling.api.scripting.SlingScriptHelper;
import org.apache.sling.api.wrappers.ResourceResolverWrapper;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;

import com.exadel.aem.toolkit.core.CoreConstants;

/**
 * Provides utility methods for creating {@link ResourceResolver} instances
 * <p><u>Note</u>: This class is not a part of the public API and is subject to change. Do not use it in your own code</p>
 */
public class ResolverUtil {

    public static final String SERVICE_USER_ID = "eak-service";

    /**
     * Default (instantiation-blocking) constructor
     */
    private ResolverUtil() {
    }

    /**
     * Creates a new {@link ResourceResolver} instance using the provided resource resolver factory
     * @param factory  The {@code ResourceResolverFactory} instance
     * @return New instance of {@code ResourceResolver}
     * @throws LoginException If the resolver cannot be created
     */
    @Nonnull
    public static ResourceResolver newResolver(@Nonnull ResourceResolverFactory factory) throws LoginException {
        return factory.getServiceResourceResolver(
            Collections.singletonMap(ResourceResolverFactory.SUBSERVICE, SERVICE_USER_ID)
        );
    }

    /**
     * Creates a new {@link ResourceResolver} instance for the given service user
     * <p>A blank {@code user} selects the default service user, and a value without {@code @} is a subservice name; both
     * use the provided resource resolver factory. A value in the {@code subService@bundleSymbolicName} format selects a
     * subservice of the named bundle and uses the resource resolver factory of that bundle instead
     * @param factory A non-null {@link ResourceResolverFactory} instance. It is ignored if {@code user} contains {@code @}
     * @param user    A nullable string that identifies the service user
     * @return A non-null {@code ResourceResolver} instance
     * @throws LoginException If the resolver cannot be created, for example, if the named bundle is missing or not active
     */
    @Nonnull
    public static ResourceResolver newResolver(
        @Nonnull ResourceResolverFactory factory,
        @Nullable String user) throws LoginException {

        Bundle bundle = FrameworkUtil.getBundle(ResolverUtil.class);
        BundleContext context = bundle != null ? bundle.getBundleContext() : null;
        return newResolver(factory, user, context);
    }

    /**
     * Creates a new {@link ResourceResolver} instance for the given user identifier using the provided resource
     * resolver factory and bundle context
     * @param factory A non-null {@link ResourceResolverFactory} instance
     * @param user    A nullable string that identifies the service user
     * @param context A nullable {@link BundleContext} instance used to locate the target bundle
     * @return A non-null {@code ResourceResolver} instance
     * @throws LoginException If the resolver cannot be created
     */
    @Nonnull
    static ResourceResolver newResolver(
        @Nonnull ResourceResolverFactory factory,
        @Nullable String user,
        @Nullable BundleContext context) throws LoginException {
        if (StringUtils.isBlank(user)) {
            return newResolver(factory);   // Use the default eak-service resolver
        }

        if (!StringUtils.contains(user, CoreConstants.SEPARATOR_AT)) {
            return factory.getServiceResourceResolver(Collections.singletonMap(ResourceResolverFactory.SUBSERVICE, user));
        }

        String localizedUserId = StringUtils.substringBefore(user, CoreConstants.SEPARATOR_AT);
        String bundleId = StringUtils.substringAfter(user, CoreConstants.SEPARATOR_AT);
        if (context == null) {
            throw new LoginException("Not running in an OSGi container");
        }
        Bundle targetBundle = Arrays
            .stream(context.getBundles())
            .filter(b -> StringUtils.equals(b.getSymbolicName(), bundleId))
            .findFirst()
            .orElse(null);
        if (targetBundle == null) {
            throw new LoginException("Could not locate required bundle: " + bundleId);
        } else if (targetBundle.getBundleContext() == null) {
            throw new LoginException("Bundle " + bundleId + " is not active");
        }
        BundleContext targetContext = targetBundle.getBundleContext();
        if (targetContext == null) {
            throw new LoginException("Bundle " + bundleId + " is not active");
        }

        AtomicReference<LoginException> nestedException = new AtomicReference<>();
        ResourceResolver resolverByTargetBundle = ServiceUtil.withService(
            ResourceResolverFactory.class,
            targetContext,
            (f, callback) -> {
                try {
                    ResourceResolver resolver = f.getServiceResourceResolver(
                        Collections.singletonMap(ResourceResolverFactory.SUBSERVICE, localizedUserId)
                    );
                    // By wrapping the resolver, we ensure that the obtained service reference will be released
                    // no sooner than the resolver is closed
                    return new ServiceReleasingResourceResolver(resolver, callback);
                } catch (LoginException e) {
                    nestedException.set(e);
                    callback.run();
                    return null;
                }
            },
            null);
        if (nestedException.get() != null) {
            throw nestedException.get();
        } else if (resolverByTargetBundle == null) {
            throw new LoginException("No resource resolver created. See above log for details");
        }
        return resolverByTargetBundle;
    }

    /**
     * Creates a new {@link ResourceResolver} instance for the default service user using the resource resolver factory
     * obtained from the provided request's Sling bindings
     * @param request A {@link SlingHttpServletRequest} instance
     * @return New instance of {@code ResourceResolver}
     * @throws LoginException If the resolver cannot be created
     */
    @Nonnull
    public static ResourceResolver newResolver(@Nonnull SlingHttpServletRequest request) throws LoginException {

        SlingBindings bindings = (SlingBindings) request.getAttribute(SlingBindings.class.getName());
        SlingScriptHelper scriptHelper = bindings != null ? (SlingScriptHelper) bindings.get(SlingBindings.SLING) : null;
        ResourceResolverFactory factory = scriptHelper != null
            ? scriptHelper.getService(ResourceResolverFactory.class)
            : null;
        if (factory == null) {
            throw new LoginException("Could not obtain ResourceResolverFactory");
        }
        return factory.getServiceResourceResolver(
            Collections.singletonMap(ResourceResolverFactory.SUBSERVICE, SERVICE_USER_ID)
        );
    }

    /**
     * Extends {@link ResourceResolverWrapper} to execute a cleanup routine when the wrapped resolver is closed
     */
    private static class ServiceReleasingResourceResolver extends ResourceResolverWrapper {

        private final Runnable onClose;
        private final AtomicBoolean closed = new AtomicBoolean();

        /**
         * Creates a new instance wrapping the given resolver
         * @param resolver The {@code ResourceResolver} instance to wrap
         * @param onClose  The routine to execute when the resolver is closed
         */
        ServiceReleasingResourceResolver(ResourceResolver resolver, Runnable onClose) {
            super(resolver);
            this.onClose = onClose;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public void close() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            try {
                super.close();
            } finally {
                onClose.run();
            }
        }
    }
}
