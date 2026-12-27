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

import java.lang.reflect.Array;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class ObjectFactoryTest {

    @Test
    public void shouldCreateEmptyTypedArrays() {
        String[] typeHints = {"String[]", "Long[]", "Double[]", "Boolean[]"};
        Class<?>[] expectedTypes = {String[].class, Long[].class, Double[].class, Boolean[].class};

        for (int i = 0; i < typeHints.length; i++) {
            Object array = ObjectFactory.newArray(typeHints[i]);
            assertNotNull(array);
            assertEquals(expectedTypes[i], array.getClass());
            assertEquals(0, Array.getLength(array));
        }
    }

    @Test
    public void shouldReturnNullForUnsupportedArrayTypes() {
        String[] typeHints = {null, "", "Object[]", "Integer[]", "String"};
        for (String typeHint : typeHints) {
            assertNull(ObjectFactory.newArray(typeHint));
        }
    }

    @Test
    public void shouldCreateNewObject() {
        InstantiableObject instance = ObjectFactory.newObject(InstantiableObject.class);
        assertNotNull(instance);
        assertEquals(InstantiableObject.class, instance.getClass());
    }

    @Test
    public void shouldReturnNullWhenInstantiationFails() {
        Class<?>[] types = {
            PrivateConstructorType.class,
            AbstractType.class,
            FailingConstructorType.class
        };

        for (Class<?> type : types) {
            assertNull(ObjectFactory.newObject(type));
        }
    }

    public static class InstantiableObject {
    }

    public abstract static class AbstractType {
        public AbstractType() {
        }
    }

    private static class PrivateConstructorType {
        private PrivateConstructorType() {
        }
    }

    public static class FailingConstructorType {
        public FailingConstructorType() {
            throw new IllegalStateException("Constructor failure");
        }
    }
}
