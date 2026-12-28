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
package com.exadel.aem.toolkit.core.injectors.utils;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import org.apache.commons.lang3.reflect.TypeUtils;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MultiValueTypeUtilTest {

    @Test
    public void shouldResolveElementType() {
        assertEquals(String.class, MultiValueTypeUtil.getElementType(String[].class));
        assertEquals(String.class, MultiValueTypeUtil.getElementType(newListType(String.class)));
        assertEquals(Map.class, MultiValueTypeUtil.getElementType(newListType(newMapType(Object.class))));
        assertEquals(Number.class, MultiValueTypeUtil.getElementType(newListType(newWildcardType(Number.class))));
        assertEquals(Object.class, MultiValueTypeUtil.getElementType(newListType(newWildcardType(Object.class))));
        assertEquals(Number.class, MultiValueTypeUtil.getElementType(newListType(Bounded.class.getTypeParameters()[0])));
        assertEquals(Object.class, MultiValueTypeUtil.getElementType(List.class));
        assertEquals(Object.class, MultiValueTypeUtil.getElementType(ArrayList.class));
        assertEquals(String.class, MultiValueTypeUtil.getElementType(Names.class));
        assertEquals(String.class, MultiValueTypeUtil.getElementType(TypeUtils.parameterize(KeyedList.class, Integer.class)));
        assertNull(MultiValueTypeUtil.getElementType(String.class));
    }

    @Test
    public void shouldResolveMapValueType() {
        assertEquals(List.class, MultiValueTypeUtil.getMapValueType(newMapType(newListType(String.class))));
        assertEquals(Number.class, MultiValueTypeUtil.getMapValueType(newMapType(newWildcardType(Number.class))));
        assertEquals(Object.class, MultiValueTypeUtil.getMapValueType(newMapType(newWildcardType(Object.class))));
        assertEquals(Object.class, MultiValueTypeUtil.getMapValueType(Map.class));
        assertEquals(String.class, MultiValueTypeUtil.getMapValueType(TypeUtils.parameterize(KeyedMap.class, Integer.class)));
        assertNull(MultiValueTypeUtil.getMapValueType(String.class));
    }

    @Test
    public void shouldDetectSupportedCollections() {
        assertTrue(MultiValueTypeUtil.isSupportedCollection(newListType(String.class), true));
        assertTrue(MultiValueTypeUtil.isSupportedCollection(ArrayList.class, false));
        assertFalse(MultiValueTypeUtil.isSupportedCollection(ArrayList.class, true));
        assertFalse(MultiValueTypeUtil.isSupportedCollection(String.class, false));
        assertFalse(MultiValueTypeUtil.isSupportedCollection(null, false));
        assertTrue(MultiValueTypeUtil.isSupportedCollectionOrArray(String[].class, true));
        assertFalse(MultiValueTypeUtil.isSupportedCollectionOrArray(String.class, true));
    }

    @Test
    public void shouldMatchSameTypeOrSubtype() {
        assertTrue(MultiValueTypeUtil.isArrayOfType(String[].class, CharSequence.class));
        assertFalse(MultiValueTypeUtil.isArrayOfType(Object[].class, String.class));
        assertTrue(MultiValueTypeUtil.isSupportedCollectionOfType(newListType(String.class), CharSequence.class, true));
        assertFalse(MultiValueTypeUtil.isSupportedCollectionOfType(newListType(Object.class), String.class, true));
        assertTrue(MultiValueTypeUtil.isMapOfValueType(newMapType(String.class), CharSequence.class));
        assertFalse(MultiValueTypeUtil.isMapOfValueType(newMapType(Object.class), String.class));
        assertFalse(MultiValueTypeUtil.isMapOfValueType(newMapType(newListType(String.class)), String.class));
        assertFalse(MultiValueTypeUtil.isMapOfValueType(Map.class, Object.class));
    }

    @Test
    public void shouldApplyElementPredicate() {
        Predicate<Class<?>> isEnum = Class::isEnum;

        assertTrue(MultiValueTypeUtil.isSupportedCollectionOrArrayOfType(newListType(TimeUnit.class), isEnum, true));
        assertTrue(MultiValueTypeUtil.isSupportedCollectionOrArrayOfType(TimeUnit[].class, isEnum, true));
        assertFalse(MultiValueTypeUtil.isSupportedCollectionOrArrayOfType(newListType(String.class), isEnum, true));
        // A missing predicate accepts each element type, but not a type that is neither a collection nor an array
        assertTrue(MultiValueTypeUtil.isSupportedCollectionOrArrayOfType(newListType(String.class), null, true));
        assertFalse(MultiValueTypeUtil.isSupportedCollectionOrArrayOfType(String.class, null, true));
    }

    private static Type newListType(Type elementType) {
        return TypeUtils.parameterize(List.class, elementType);
    }

    private static Type newMapType(Type valueType) {
        return TypeUtils.parameterize(Map.class, String.class, valueType);
    }

    private static Type newWildcardType(Class<?> upperBound) {
        return TypeUtils.wildcardType().withUpperBounds(upperBound).build();
    }

    private interface Names extends List<String> {
    }

    private static class Bounded<T extends Number> {
    }

    private static class KeyedList<K> extends ArrayList<String> {
    }

    private static class KeyedMap<K> extends HashMap<K, String> {
    }
}
