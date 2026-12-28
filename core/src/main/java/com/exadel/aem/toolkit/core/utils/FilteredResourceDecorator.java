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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.stream.StreamSupport;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.AbstractResource;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceMetadata;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceUtil;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.wrappers.ValueMapDecorator;
import org.apache.sling.jcr.resource.api.JcrResourceConstants;
import com.day.cq.commons.jcr.JcrConstants;

import com.exadel.aem.toolkit.core.CoreConstants;

/**
 * Decorates a {@link Resource} so that only properties and children whose names match a provided prefix and/or
 * postfix are exposed. Matching prefix and postfix fragments are removed from exposed property names, and child
 * lookups complete requested names with the same fragments before delegating to the underlying resource
 */
class FilteredResourceDecorator extends AbstractResource {

    private final Resource base;
    private final String prefix;
    private final String postfix;
    private ValueMap filteredValueMap;

    /**
     * Creates a new filtered resource decorator over the provided base resource
     * @param base    A non-null {@link Resource} whose properties and children are filtered
     * @param prefix  A nullable prefix that property and child names must start with
     * @param postfix A nullable postfix that property and child names must end with
     */
    FilteredResourceDecorator(@Nonnull Resource base, @Nullable String prefix, @Nullable String postfix) {
        this.base = base;
        this.prefix = prefix;
        this.postfix = postfix;
    }

    /* ----------------
       Resource members
       ---------------- */

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public String getPath() {
        return base.getPath();
    }

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public String getName() {
        return base.getName();
    }

    /**
     * {@inheritDoc}
     */
    @Nullable
    @Override
    public Resource getParent() {
        return base.getParent();
    }

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public Iterator<Resource> listChildren() {
        return StreamSupport.stream(this.base.getChildren().spliterator(), false)
            .filter(resource -> isMatchByPrefixOrPostfix(resource.getName(), prefix, postfix))
            .iterator();
    }

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public Iterable<Resource> getChildren() {
        return this::listChildren;
    }

    /**
     * {@inheritDoc}
     */
    @Nullable
    @Override
    public Resource getChild(@Nonnull String name) {
        String normalizedName = normalizeChildName(name);
        String finalName = StringUtils.defaultIfEmpty(injectPrefixAndPostfix(normalizedName), CoreConstants.SELF_PATH);
        return base.getChild(finalName);
    }

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public String getResourceType() {
        return base.getResourceType();
    }

    /**
     * {@inheritDoc}
     */
    @Nullable
    @Override
    public String getResourceSuperType() {
        return base.getResourceSuperType();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean hasChildren() {
        return listChildren().hasNext();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isResourceType(String value) {
        return base.isResourceType(value);
    }

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public ResourceMetadata getResourceMetadata() {
        return base.getResourceMetadata();
    }

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public ResourceResolver getResourceResolver() {
        return base.getResourceResolver();
    }

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public ValueMap getValueMap() {
        if (filteredValueMap == null) {
            filteredValueMap = filter(base.getValueMap(), prefix, postfix);
        }
        return filteredValueMap;
    }

    /**
     * {@inheritDoc}
     */
    @Nullable
    @Override
    public <T> T adaptTo(@Nonnull Class<T> adapterClass) {
        if (ValueMap.class.equals(adapterClass)) {
            return adapterClass.cast(getValueMap());
        }
        return super.adaptTo(adapterClass);
    }

    /* ---------------
       Utility methods
       --------------- */

    /**
     * Normalizes the given child name into an absolute resource path when it contains path separators or refers to
     * the current or parent resource
     * @param name A non-null child name as passed to {@link Resource#getChild(String)}
     * @return A non-null normalized child name or absolute resource path
     */
    private String normalizeChildName(String name) {
        if (!StringUtils.contains(name, CoreConstants.SEPARATOR_SLASH)
            && !StringUtils.equalsAny(name, CoreConstants.SELF_PATH, CoreConstants.PARENT_PATH)) {
            return name;
        }
        String normalizedName = StringUtils.startsWith(name, CoreConstants.SEPARATOR_SLASH)
            ? name
            : base.getPath() + CoreConstants.SEPARATOR_SLASH + name;
        return ResourceUtil.normalize(normalizedName);
    }

    /**
     * Injects the configured prefix and/or postfix into the immediate child segment of the given path. If the path is
     * an absolute path inside the underlying resource, only the segment that refers to an immediate child is completed
     * @param name A non-null relative or absolute path to resolve
     * @return A non-null path with the prefix and/or postfix injected where applicable
     */
    private String injectPrefixAndPostfix(String name) {
        if (StringUtils.startsWith(name, base.getPath() + CoreConstants.SEPARATOR_SLASH)) {
            String childChunk = StringUtils.substring(name, base.getPath().length() + 1);
            String descendantChunk = StringUtils.EMPTY;
            if (StringUtils.contains(childChunk, CoreConstants.SEPARATOR_SLASH)) {
                descendantChunk = childChunk.substring(childChunk.indexOf(CoreConstants.SEPARATOR_SLASH));
                childChunk = StringUtils.substringBefore(childChunk, CoreConstants.SEPARATOR_SLASH);
            }
            return base.getPath() + CoreConstants.SEPARATOR_SLASH + injectPrefixAndPostfix(childChunk) + descendantChunk;
        }
        if (StringUtils.contains(name, CoreConstants.SEPARATOR_SLASH)) {
            return name;
        }
        String result = name;
        if (StringUtils.isNotEmpty(prefix) && !StringUtils.startsWith(name, prefix)) {
            result = prefix + name;
        }
        if (StringUtils.isNotEmpty(postfix) && !StringUtils.endsWith(name, postfix)) {
            result += postfix;
        }
        return result;
    }

    /**
     * Creates a value map containing only the properties matching the provided prefix and/or postfix, with matching
     * fragments removed from the property names. The {@code jcr:primaryType} property is always retained, and
     * {@code sling:resourceType} is retained when present in the source map
     * @param source  A non-null {@link ValueMap} containing the properties to filter
     * @param prefix  A nullable prefix that property names must start with
     * @param postfix A nullable postfix that property names must end with
     * @return A non-null {@code ValueMap} with the filtered properties
     */
    private static ValueMap filter(ValueMap source, String prefix, String postfix) {
        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            if (!isMatchByPrefixOrPostfix(entry.getKey(), prefix, postfix)) {
                continue;
            }
            result.put(clearPrefixOrPostfix(entry.getKey(), prefix, postfix), entry.getValue());
        }
        result.put(
            JcrConstants.JCR_PRIMARYTYPE,
            source.getOrDefault(JcrConstants.JCR_PRIMARYTYPE, JcrConstants.NT_UNSTRUCTURED));

        if (source.containsKey(JcrResourceConstants.SLING_RESOURCE_TYPE_PROPERTY)) {
            result.put(
                JcrResourceConstants.SLING_RESOURCE_TYPE_PROPERTY,
                source.get(JcrResourceConstants.SLING_RESOURCE_TYPE_PROPERTY));
        }
        return new ValueMapDecorator(result);
    }

    /**
     * Checks whether the given property or resource name matches the provided prefix and/or postfix. If both the
     * prefix and the postfix are null or empty, every name matches
     * @param property A non-null property or resource name to check
     * @param prefix   A nullable prefix that the name must start with
     * @param postfix  A nullable postfix that the name must end with
     * @return True or false
     */
    private static boolean isMatchByPrefixOrPostfix(String property, String prefix, String postfix) {
        if (StringUtils.isNotEmpty(prefix) && StringUtils.isNotEmpty(postfix)) {
            return isMatchByPrefix(property, prefix) && isMatchByPostfix(property, postfix);
        }
        if (StringUtils.isNotEmpty(prefix) && StringUtils.isEmpty(postfix)) {
            return isMatchByPrefix(property, prefix);
        }
        if (StringUtils.isEmpty(prefix) && StringUtils.isNotEmpty(postfix)) {
            return isMatchByPostfix(property, postfix);
        }
        return true;
    }

    /**
     * Checks whether the given property name matches the provided prefix. A possible namespace prefix in the property
     * name is ignored when matching
     * @param property A non-null property name to check
     * @param prefix   A non-null prefix that the property name must start with
     * @return True or false
     */
    private static boolean isMatchByPrefix(String property, String prefix) {
        if (StringUtils.contains(property, CoreConstants.SEPARATOR_COLON)) {
            return StringUtils.startsWith(
                StringUtils.substringAfter(property, CoreConstants.SEPARATOR_COLON),
                prefix);
        }
        return StringUtils.startsWith(property, prefix);
    }

    /**
     * Checks whether the given property name matches the provided postfix
     * @param property A non-null property name to check
     * @param postfix  A non-null postfix that the property name must end with
     * @return True or false
     */
    private static boolean isMatchByPostfix(String property, String postfix) {
        return StringUtils.endsWith(property, postfix);
    }

    /**
     * Removes the provided prefix and/or postfix from the given property name when present
     * @param property A non-null property name to process
     * @param prefix   A nullable prefix to remove
     * @param postfix  A nullable postfix to remove
     * @return A non-null property name without the matching prefix and/or postfix
     */
    private static String clearPrefixOrPostfix(String property, String prefix, String postfix) {
        String result = property;
        if (StringUtils.isNotEmpty(prefix)) {
            result = clearPrefix(result, prefix);
        }
        if (StringUtils.isNotEmpty(postfix)) {
            result = clearPostfix(result, postfix);
        }
        return result;
    }

    /**
     * Removes the provided prefix from the given property name. A possible namespace prefix in the property name is
     * preserved
     * @param property A non-null property name to process
     * @param prefix   A nullable prefix to remove
     * @return A non-null property name without the prefix
     */
    private static String clearPrefix(String property, String prefix) {
        if (StringUtils.isEmpty(prefix)) {
            return property;
        }
        if (StringUtils.contains(property, CoreConstants.SEPARATOR_COLON)
            && StringUtils.startsWith(StringUtils.substringAfter(property, CoreConstants.SEPARATOR_COLON), prefix)) {

            return StringUtils.substringBefore(property, CoreConstants.SEPARATOR_COLON)
                + CoreConstants.SEPARATOR_COLON
                + StringUtils.substringAfter(property, CoreConstants.SEPARATOR_COLON + prefix);
        }
        return StringUtils.removeStart(property, prefix);
    }

    /**
     * Removes the provided postfix from the given property name
     * @param property A non-null property name to process
     * @param postfix  A nullable postfix to remove
     * @return A non-null property name without the postfix
     */
    private static String clearPostfix(String property, String postfix) {
        return StringUtils.removeEnd(property, postfix);
    }

}
