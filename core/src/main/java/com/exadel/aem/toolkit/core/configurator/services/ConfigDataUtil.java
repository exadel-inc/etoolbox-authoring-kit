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

import java.lang.reflect.Array;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Date;
import java.util.Dictionary;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.ClassUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.wrappers.ValueMapDecorator;
import org.osgi.service.cm.Configuration;

import com.exadel.aem.toolkit.core.CoreConstants;
import com.exadel.aem.toolkit.core.configurator.ConfiguratorConstants;
import com.exadel.aem.toolkit.core.utils.ObjectFactory;
import com.exadel.aem.toolkit.core.utils.ObjectInspector;
import com.exadel.aem.toolkit.core.utils.ValueMapUtil;

/**
 * Provides utility methods to work with {@link Configuration} instances and their properties
 */
class ConfigDataUtil {

    private static final List<String> EXCLUDED_KEYS = Arrays.asList(
        "service.pid",
        "service.factoryPid",
        ConfiguratorConstants.ATTR_NAME_HINT);

    private static final String SNAPSHOT_DATA_PREFIX = ConfiguratorConstants.NN_DATA + CoreConstants.SEPARATOR_SLASH;

    /**
     * Default (instantiation-restricting) constructor
     */
    private ConfigDataUtil() {
    }

    /* ---------------
       Data extraction
       --------------- */

    /**
     * Extracts backup values from the specified {@link Configuration} instance
     * @param value The source configuration
     * @return The non-null dictionary of values
     */
    public static Dictionary<String, Object> getBackup(Configuration value) {
        return getData(
            value,
            key -> key.endsWith(ConfiguratorConstants.SUFFIX_BACKUP),
            key -> ConfiguratorConstants.SUFFIX_BACKUP.equals(key) ? key : StringUtils.removeEnd(key, ConfiguratorConstants.SUFFIX_BACKUP));
    }

    /**
     * Extracts the valid (non-backup and non-embargoed) values from the specified {@link Configuration} instance
     * @param value The source configuration
     * @return The non-null dictionary of values
     */
    public static Dictionary<String, Object> getData(Configuration value) {
        return getData(
            value,
            key -> !EXCLUDED_KEYS.contains(key)
                && !key.startsWith(ConfiguratorConstants.ATTR_CONFIGURATOR)
                && !key.endsWith(ConfiguratorConstants.SUFFIX_BACKUP),
            UnaryOperator.identity());
    }

    /**
     * Extracts values from the specified {@link Configuration} instance according to the provided filter and modifier
     * @param value    The source configuration
     * @param filter   A predicate to filter out unwanted keys
     * @param modifier A function to modify the keys that pass the filter
     * @return Dictionary of values
     */
    private static Dictionary<String, Object> getData(
        Configuration value,
        Predicate<String> filter,
        UnaryOperator<String> modifier) {

        Dictionary<String, Object> result = new Hashtable<>();
        Dictionary<String, Object> properties = value != null ? value.getProperties() : null;
        if (value == null || properties == null) {
            return result;
        }
        Enumeration<String> keys = properties.keys();
        while (keys.hasMoreElements()) {
            String key = keys.nextElement();
            if (ValueMapUtil.isIgnorable(key) || isTypeHintKey(key) || !filter.test(key)) {
                continue;
            }
            result.put(modifier.apply(key), properties.get(key));
        }
        return result;
    }

    /**
     * Captures the configuration node and its data child properties in one map for detecting changes between reads.
     * <p>Properties of the {@code data} child are stored with a {@code data/} prefix. A {@code data/} marker records
     * whether the child exists, so an empty data node differs from a missing child. The slash cannot occur in a JCR
     * property name, so the marker cannot collide with a real property
     * @param configResource A non-null resource representing the configuration node
     * @return A non-null map with property values
     */
    static Map<String, Object> getSnapshot(Resource configResource) {
        Map<String, Object> snapshot = new HashMap<>(configResource.getValueMap());
        Resource dataResource = configResource.getChild(ConfiguratorConstants.NN_DATA);
        if (dataResource != null) {
            snapshot.put(SNAPSHOT_DATA_PREFIX, Boolean.TRUE);
            for (Map.Entry<String, Object> entry : dataResource.getValueMap().entrySet()) {
                snapshot.put(SNAPSHOT_DATA_PREFIX + entry.getKey(), entry.getValue());
            }
        }
        return snapshot;
    }

    /**
     * Returns a copy of the provided properties map with the empty-value marker replaced with an empty string and
     * declared empty multi-value attributes replaced with typed empty arrays
     * @param properties A nullable {@code Map} of source properties; the method returns an empty map for {@code null}
     * @return A non-null map with normalized values
     */
    static Map<String, Object> normalize(Map<String, Object> properties) {
        Map<String, Object> result = new HashMap<>();
        if (properties == null) {
            return result;
        }
        Map<String, String> declaredMultiValues = new HashMap<>();
        for (Map.Entry<String, Object> entry : properties.entrySet()) {
            String key = entry.getKey();
            if (key.endsWith(ConfiguratorConstants.SUFFIX_TYPE_HINT)) {
                if (entry.getValue() instanceof String) {
                    declaredMultiValues.put(
                        StringUtils.removeEnd(key, ConfiguratorConstants.SUFFIX_TYPE_HINT),
                        (String) entry.getValue());
                }
                continue;
            }
            result.put(
                key,
                ConfiguratorConstants.VALUE_EMPTY.equals(entry.getValue()) ? StringUtils.EMPTY : entry.getValue());
        }
        for (Map.Entry<String, String> entry : declaredMultiValues.entrySet()) {
            if (!ObjectInspector.isEmpty(result.get(entry.getKey()))) {
                continue;
            }
            Object emptyArray = ObjectFactory.newArray(entry.getValue());
            if (emptyArray != null) {
                result.put(entry.getKey(), emptyArray);
            }
        }
        return result;
    }

    /**
     * Converts a {@link Dictionary} instance to a {@link Map} instance, excluding system properties and properties
     * with unsupported value types
     * @param dictionary The source dictionary
     * @return The resulting map
     */
    static Map<String, Object> toMap(Dictionary<String, ?> dictionary) {
        Map<String, Object> valueMap = new HashMap<>();
        if (dictionary == null) {
            return new ValueMapDecorator(new Hashtable<>());
        }
        for (Enumeration<String> keys = dictionary.keys(); keys.hasMoreElements();) {
            String key = keys.nextElement();
            if (EXCLUDED_KEYS.contains(key)
                || key.endsWith(ConfiguratorConstants.SUFFIX_BACKUP)
                || isTypeHintKey(key)) {
                continue;
            }
            Object value = dictionary.get(key);
            if (isValid(value)) {
                valueMap.put(key, value);
            }
        }
        return new ValueMapDecorator(valueMap);
    }

    /* ---------------
       Equality checks
       --------------- */

    /**
     * Checks if the provided {@link Dictionary} contains all the values from the provided {@code Map}
     * @param dictionary The dictionary (usually a collection of values derived from an OSGi configuration)
     * @param map        The map (usually a collection of values derived from a JCR resource)
     * @return True or false
     */
    public static boolean containsAll(Dictionary<String, ?> dictionary, Map<String, Object> map) {
        if (dictionary == null && map == null) {
            return true;
        } else if (dictionary == null) {
            return false;
        }
        Map<String, Object> dictAsMap = toMap(dictionary);
        map = ValueMapUtil.excludeSystemProperties(normalize(map));
        if (dictAsMap.size() < MapUtils.size(map)) {
            return false;
        }
        for (String key : map.keySet()) {
            Object dictValue = dictAsMap.get(key);
            Object mapValue = map.get(key);
            if (mapValue == null) {
                continue;
            } else if (dictValue == null) {
                return false;
            }
            if (isCollection(dictValue) && isCollection(mapValue)) {
                if (!collectionsEqual(dictValue, mapValue)) {
                    return false;
                }
            } else if (isCollection(dictValue) || isCollection(mapValue)) {
                return false;
            } else if (
                ClassUtils.isPrimitiveOrWrapper(dictValue.getClass())
                    && ClassUtils.isPrimitiveOrWrapper(mapValue.getClass())
            ) {
                if (!primitivesEqual(dictValue, mapValue)) {
                    return false;
                }
            } else if (!Objects.equals(dictValue, mapValue)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether the specified objects that adhere to {@link ConfigDataUtil#isCollection(Object)}{@code == true} are equal
     * @param first  The first collection object
     * @param second The second collection object
     * @return True or false
     */
    private static boolean collectionsEqual(Object first, Object second) {
        Object firstArray = first.getClass().isArray() ? first : ((List<?>) first).toArray();
        Object secondArray = second.getClass().isArray() ? second : ((List<?>) second).toArray();
        if (Array.getLength(firstArray) != Array.getLength(secondArray)) {
            return false;
        }
        for (int i = 0; i < Array.getLength(firstArray); i++) {
            Object firstValue = Array.get(firstArray, i);
            Object secondValue = Array.get(secondArray, i);
            if (firstValue == null && secondValue == null) {
                continue;
            }
            if (firstValue == null || secondValue == null) {
                return false;
            }
            if (ClassUtils.isPrimitiveOrWrapper(firstValue.getClass())
                && ClassUtils.isPrimitiveOrWrapper(secondValue.getClass())
                && !primitivesEqual(firstValue, secondValue)) {
                return false;
            }
            if (!Objects.equals(firstValue, secondValue)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether the specified dates, which can each be a {@code Calendar} or a {@code Date}, represent the same time
     * @param first  The first date
     * @param second The second date
     * @return True or false
     */
    private static boolean datesEqual(Object first, Object second) {
        long firstTime = first instanceof Calendar
            ? ((Calendar) first).getTimeInMillis()
            : ((Date) first).getTime();
        long secondTime = second instanceof Calendar
            ? ((Calendar) second).getTimeInMillis()
            : ((Date) second).getTime();
        return firstTime == secondTime;
    }

    /**
     * Compares two property maps, with type conversion for dates, arrays, and collections
     * @param first  A nullable first property map
     * @param second A nullable second property map
     * @return True or false
     */
    static boolean mapsEqual(Map<String, Object> first, Map<String, Object> second) {
        if (first == null || second == null) {
            return first == second;
        }
        if (!first.keySet().equals(second.keySet())) {
            return false;
        }
        for (Map.Entry<String, Object> entry : first.entrySet()) {
            if (!valuesEqual(entry.getValue(), second.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Compares two primitive or wrapper values after converting each to its wrapper type
     * @param first  The first value
     * @param second The second value
     * @return True or false
     */
    private static boolean primitivesEqual(Object first, Object second) {
        return Objects.equals(
            ClassUtils.primitiveToWrapper(first.getClass()).cast(first),
            ClassUtils.primitiveToWrapper(second.getClass()).cast(second)
        );
    }

    /**
     * Compares two property values, with type conversion for dates, arrays, and collections
     * @param first  A nullable first value
     * @param second A nullable second value
     * @return True or false
     */
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    static boolean valuesEqual(Object first, Object second) {
        if (first == second) {
            return true;
        }
        if (first == null || second == null) {
            return false;
        }
        if (isDate(first) && isDate(second)) {
            return datesEqual(first, second);
        }
        if (isCollection(first) && isCollection(second)) {
            return collectionsEqual(first, second);
        }
        if (isCollection(first) || isCollection(second)) {
            return false;
        }
        if (ClassUtils.isPrimitiveOrWrapper(first.getClass())
            && ClassUtils.isPrimitiveOrWrapper(second.getClass())) {
            return primitivesEqual(first, second);
        }
        return Objects.equals(first, second);
    }

    /* --------------
       Type detection
       -------------- */

    /**
     * Determines whether the specified value is a {@link List} or an array)
     * @param value The value to check
     * @return True or false
     */
    private static boolean isCollection(Object value) {
        return value instanceof List || value.getClass().isArray();
    }

    /**
     * Determines whether the specified value is a {@link Calendar} or a {@link Date}
     * @param value The value to check
     * @return True or false
     */
    private static boolean isDate(Object value) {
        return value instanceof Calendar || value instanceof Date;
    }

    /**
     * Determines whether the specified property name represents a JCR type hint declaration
     * @param key The property name to check
     * @return True or false
     */
    private static boolean isTypeHintKey(String key) {
        if (key == null) {
            return false;
        }
        String baseKey = StringUtils.removeEnd(key, ConfiguratorConstants.SUFFIX_BACKUP);
        return baseKey.endsWith(ConfiguratorConstants.SUFFIX_TYPE_HINT);
    }

    /**
     * Checks if the specified attribute value is of a supported type
     * @param attribute The attribute value to check
     * @return True or false
     */
    private static boolean isValid(Object attribute) {
        if (attribute == null) {
            return false;
        }
        if (attribute.getClass().isArray()) {
            return isValidType(attribute.getClass().getComponentType());
        }
        if (attribute instanceof List) {
            return ((Collection<?>) attribute).stream().allMatch(e -> e != null && isValidType(e.getClass()));
        }
        return isValidType(attribute.getClass());
    }

    /**
     * Checks if the specified type is supported
     * @param type The type to check
     * @return True or false
     */
    private static boolean isValidType(Class<?> type) {
        return ClassUtils.isPrimitiveOrWrapper(type) || String.class.equals(type);
    }
}
