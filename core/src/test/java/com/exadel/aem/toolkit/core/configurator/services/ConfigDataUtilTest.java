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
import java.util.Dictionary;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.Map;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.junit.Test;
import org.osgi.service.cm.Configuration;
import static junitx.framework.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.exadel.aem.toolkit.core.configurator.ConfiguratorConstants;

public class ConfigDataUtilTest {

    @Test
    public void shouldConvertDictionaryToValueMap() {
        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("string.property", "test value");
        dictionary.put("int.property", 42);
        dictionary.put("boolean.property", true);
        dictionary.put("double.property", 3.14);

        dictionary.put("string.array", new String[]{"value1", "value2"});
        dictionary.put("int.array", new int[]{1, 2, 3});

        dictionary.put("string.list", Arrays.asList("value1", "value2"));
        dictionary.put("int.list", Arrays.asList(1, 2, 3));
        dictionary.put("mixed.list", Arrays.asList("string", 42, true));
        dictionary.put("null.list", Arrays.asList("value", null, "another"));
        String typeHintKey = "longArray" + ConfiguratorConstants.SUFFIX_TYPE_HINT;
        dictionary.put(typeHintKey, "Long[]");

        Map<String, Object> result = ConfigDataUtil.toMap(dictionary);
        assertNotNull(result);

        assertEquals("test value", result.get("string.property"));
        assertEquals(42, result.get("int.property"));
        assertEquals(Boolean.TRUE, result.get("boolean.property"));
        assertEquals(3.14, result.get("double.property"));

        assertEquals(2, Array.getLength(result.get("string.array")));
        assertEquals(3, Array.getLength(result.get("int.array")));

        assertEquals(2, CollectionUtils.size(result.get("string.list")));
        assertEquals(3, CollectionUtils.size(result.get("int.list")));
        assertEquals(3, CollectionUtils.size(result.get("mixed.list")));
        assertNull(result.get("null.list")); // Should be filtered out due to null element
        assertNull(result.get(typeHintKey));
    }

    @Test
    public void shouldNormalizeEmptyValueMarker() {
        Map<String, Object> source = new HashMap<>();
        source.put("string.property", ConfiguratorConstants.VALUE_EMPTY);
        source.put("empty.property", StringUtils.EMPTY);
        source.put("normal.property", "test value");
        source.put("int.property", 42);

        Map<String, Object> result = ConfigDataUtil.normalize(source);

        assertEquals(StringUtils.EMPTY, result.get("string.property"));
        assertEquals(StringUtils.EMPTY, result.get("empty.property"));
        assertEquals("test value", result.get("normal.property"));
        assertEquals(42, result.get("int.property"));
        assertEquals(ConfiguratorConstants.VALUE_EMPTY, source.get("string.property"));
        assertTrue(ConfigDataUtil.normalize(null).isEmpty());
    }

    @Test
    public void shouldNormalizeDeclaredEmptyArrays() {
        Map<String, Object> source = new HashMap<>();
        source.put("stringArray" + ConfiguratorConstants.SUFFIX_TYPE_HINT, "String[]");
        source.put("longArray" + ConfiguratorConstants.SUFFIX_TYPE_HINT, "Long[]");
        source.put("doubleArray" + ConfiguratorConstants.SUFFIX_TYPE_HINT, "Double[]");
        source.put("booleanArray" + ConfiguratorConstants.SUFFIX_TYPE_HINT, "Boolean[]");
        source.put("unknownArray" + ConfiguratorConstants.SUFFIX_TYPE_HINT, "Object[]");
        source.put("existingArray" + ConfiguratorConstants.SUFFIX_TYPE_HINT, "String[]");
        source.put("existingArray", new String[]{"value", "another"});

        Map<String, Object> result = ConfigDataUtil.normalize(source);

        assertEquals(5, result.size());
        assertEquals(String[].class, result.get("stringArray").getClass());
        assertEquals(0, Array.getLength(result.get("stringArray")));
        assertEquals(Long[].class, result.get("longArray").getClass());
        assertEquals(0, Array.getLength(result.get("longArray")));
        assertEquals(Double[].class, result.get("doubleArray").getClass());
        assertEquals(0, Array.getLength(result.get("doubleArray")));
        assertEquals(Boolean[].class, result.get("booleanArray").getClass());
        assertEquals(0, Array.getLength(result.get("booleanArray")));
        assertEquals(2, Array.getLength(result.get("existingArray")));
    }

    @Test
    public void shouldExcludeServiceProperties() {
        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("service.pid", "com.example.service");
        dictionary.put("service.factoryPid", "com.example.factory");
        dictionary.put("normal.property", "test value");

        Map<String, Object> result = ConfigDataUtil.toMap(dictionary);
        assertNotNull(result);
        assertEquals("test value", result.get("normal.property"));
        assertNull(result.get("service.pid"));
        assertNull(result.get("service.factoryPid"));
    }

    @Test
    public void shouldExcludeUnsupportedTypesFromMap() {
        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("string.property", "valid");
        dictionary.put("object.property", new Object());

        Map<String, Object> result = ConfigDataUtil.toMap(dictionary);
        assertNotNull(result);
        assertEquals("valid", result.get("string.property"));
        assertNull(result.get("object.property"));
    }

    @Test
    public void shouldHandleEmptyDictionary() {
        Dictionary<String, Object> dictionary = new Hashtable<>();

        Map<String, Object> result = ConfigDataUtil.toMap(dictionary);
        assertNotNull(result);
        assertTrue(result.isEmpty());

        dictionary = null;

        result = ConfigDataUtil.toMap(dictionary);
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @SuppressWarnings({"UnnecessaryBoxing"})
    @Test
    public void shouldReturnTrueIfDictionaryContainsMap() {
        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("string.property", "test value");
        dictionary.put("int.property", 42);
        dictionary.put("long.property", 42L);
        dictionary.put("boolean.property", true);
        dictionary.put("string.array", new String[]{"value1", "value2"});
        dictionary.put("int.list", Arrays.asList(1, 2, 3));
        dictionary.put("ignored", new String[0]);
        dictionary.put("dummy$backup$", "dummy"); // Should be ignored

        Map<String, Object> map = new HashMap<>();
        map.put("long.property", Long.valueOf(42L));
        map.put("boolean.property", Boolean.valueOf(true));
        map.put("string.array", new String[]{"value1", "value2"});
        map.put("int.list", Arrays.asList(1, 2, new Integer("3")));
        map.put("ignored" + ConfiguratorConstants.SUFFIX_TYPE_HINT, "String[]");

        assertTrue(ConfigDataUtil.containsAll(dictionary, map));
        map.put("string.array", Arrays.asList("value1", "value2"));
        assertTrue(ConfigDataUtil.containsAll(dictionary, map));
    }

    @Test
    public void shouldReturnFalseIfDictionaryAndMapIntersect() {
        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("string.property", "test value");
        dictionary.put("int.property", 42);

        Map<String, Object> map = new HashMap<>();
        map.put("string.property", "different value");
        map.put("int.property", 42);

        assertFalse(ConfigDataUtil.containsAll(dictionary, map));
    }

    @Test
    public void shouldCompareAllPrimitiveProperties() {
        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("boolean", true);
        dictionary.put("string", "stored value");

        Map<String, Object> map = new HashMap<>();
        map.put("boolean", true);
        map.put("string", "different value");

        // The keys place "boolean" before "string" in HashMap iteration order
        assertFalse(ConfigDataUtil.containsAll(dictionary, map));

        dictionary = new Hashtable<>();
        dictionary.put("enabled", true);
        dictionary.put("string", "stored value");

        map = new HashMap<>();
        map.put("enabled", true);
        map.put("string", "different value");

        // The keys place "string" before "enabled" in HashMap iteration order
        assertFalse(ConfigDataUtil.containsAll(dictionary, map));
    }

    @Test
    public void shouldHandleNullValuesInContainsAll() {
        assertTrue(ConfigDataUtil.containsAll(null, null));
        assertTrue(ConfigDataUtil.containsAll(new Hashtable<>(), null));
        assertFalse(ConfigDataUtil.containsAll(null, new HashMap<>()));

        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("string.property", "test value");

        Map<String, Object> map = new HashMap<>();
        map.put("string.property", "test value");
        map.put("null.property", null);

        assertTrue(ConfigDataUtil.containsAll(dictionary, map));
    }

    @Test
    public void shouldIgnoreServicePropertiesInContainsAll() {
        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("service.pid", "com.example.service");
        dictionary.put("service.factoryPid", "com.example.factory");
        dictionary.put("string.property", "test value");

        Map<String, Object> map = new HashMap<>();
        map.put("string.property", "test value");

        assertTrue(ConfigDataUtil.containsAll(dictionary, map));
    }

    @Test
    public void shouldCompareArraysAndLists() {
        Dictionary<String, Object> dictionary = new Hashtable<>();
        dictionary.put("array.property", new String[]{"value1", "value2"});

        Map<String, Object> map = new HashMap<>();
        map.put("array.property", Arrays.asList("value1", "value2"));

        assertTrue(ConfigDataUtil.containsAll(dictionary, map));
    }

    @Test
    public void shouldExtractBackupValues() {
        Configuration configuration = createMockConfiguration();

        Dictionary<String, Object> result = ConfigDataUtil.getBackup(configuration);
        assertNotNull(result);

        assertEquals("backup value 1", result.get("property1"));
        assertEquals("backup value 2", result.get("property2"));
        assertEquals(42, result.get("number"));
        assertNull(result.get("normal.property")); // Should not be included as it's not a backup
        assertNull(result.get("service.pid")); // Should not be included as it's not a backup
        assertNull(result.get("property1" + ConfiguratorConstants.SUFFIX_TYPE_HINT)); // Should be excluded
    }

    @Test
    public void shouldExtractValidData() {
        Configuration configuration = createMockConfiguration();

        Dictionary<String, Object> result = ConfigDataUtil.getData(configuration);
        assertNotNull(result);

        assertEquals("test value", result.get("normal.property"));
        assertEquals(123, result.get("another.property"));
        assertEquals(true, result.get("boolean.property"));
        assertNull(result.get("service.pid")); // Should be excluded
        assertNull(result.get("service.factoryPid")); // Should be excluded
        assertNull(result.get("property1" + ConfiguratorConstants.SUFFIX_BACKUP)); // Should be excluded
        assertNull(result.get(ConfiguratorConstants.ATTR_CONFIGURATOR)); // Should be excluded
        assertNull(result.get(ConfiguratorConstants.ATTR_NAME_HINT)); // Should be excluded
        assertNull(result.get("normal.property" + ConfiguratorConstants.SUFFIX_TYPE_HINT)); // Should be excluded
    }

    private Configuration createMockConfiguration() {
        Configuration configuration = mock(Configuration.class);

        Dictionary<String, Object> props = new Hashtable<>();

        // Normal properties that should be included in getData
        props.put("normal.property", "test value");
        props.put("another.property", 123);
        props.put("boolean.property", true);
        props.put("normal.property" + ConfiguratorConstants.SUFFIX_TYPE_HINT, "String");

        // Backup properties that should be included in getBackup
        props.put("property1" + ConfiguratorConstants.SUFFIX_BACKUP, "backup value 1");
        props.put("property2" + ConfiguratorConstants.SUFFIX_BACKUP, "backup value 2");
        props.put("number" + ConfiguratorConstants.SUFFIX_BACKUP, 42);
        props.put("property1" + ConfiguratorConstants.SUFFIX_TYPE_HINT + ConfiguratorConstants.SUFFIX_BACKUP, "String[]");

        // Excluded properties
        props.put("service.pid", "com.example.service");
        props.put("service.factoryPid", "com.example.factory");
        props.put(ConfiguratorConstants.ATTR_CONFIGURATOR, "layout.value");
        props.put(ConfiguratorConstants.ATTR_NAME_HINT, "name.hint");

        when(configuration.getProperties()).thenReturn(props);
        when(configuration.getPid()).thenReturn("test.pid");
        when(configuration.getFactoryPid()).thenReturn("test.factory.pid");

        return configuration;
    }
}
