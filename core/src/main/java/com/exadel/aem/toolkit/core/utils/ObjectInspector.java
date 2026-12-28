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

import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Map;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.factory.ModelFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Contains utility methods for retrieving generic characteristics of objects and types
 * <p><u>Note</u>: This class is not a part of the public API and is subject to change. Do not use it in your own
 * code</p>
 */
public class ObjectInspector {

    private static final Logger LOG = LoggerFactory.getLogger(ObjectInspector.class);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * Default (instantiation-restricting) constructor
     */
    private ObjectInspector() {
    }

    /**
     * Retrieves the {@code Class} reference that signifies the "raw" part of a parametrized type entity. E.g., for the
     * {@code List<String>} type, the {@code List} is returned. If the given value is not a parametrized one, the type
     * itself is returned
     * @param value A nullable {@code Type} reference that matches a Java class member
     * @return A nullable {@code Class} object. {@code null} is returned if casting the type to {@code Class} is not
     * possible (e.g., an empty value is provided)
     */
    @Nullable
    public static Class<?> getRawType(@Nullable Type value) {
        if (value instanceof ParameterizedType) {
            return (Class<?>) ((ParameterizedType) value).getRawType();
        } else if (value instanceof Class<?>) {
            return (Class<?>) value;
        }
        return null;
    }

    /**
     * Gets whether the given value can be considered an "empty" object. An "empty" object is either {@code null}, or
     * an empty array, iterable, or map
     * @param value Arbitrary object
     * @return True or false
     */
    public static boolean isEmpty(@Nullable Object value) {
        if (value == null) {
            return true;
        }
        if (value.getClass().isArray()) {
            return Array.getLength(value) == 0;
        }
        if (value instanceof Iterable<?>) {
            return !((Iterable<?>) value).iterator().hasNext();
        }
        if (value instanceof Map<?, ?>) {
            return ((Map<?, ?>) value).isEmpty();
        }
        return false;
    }

    /**
     * Gets whether the given string value represents a valid JSON object
     * @param value A nullable string value
     * @return True or false
     */
    public static boolean isJson(@Nullable String value) {
        if (StringUtils.isBlank(value)) {
            return false;
        }
        try {
            OBJECT_MAPPER.readTree(value);
            return true;
        } catch (JsonProcessingException e) {
            return false;
        } catch (IOException e) {
            LOG.warn("Could not parse string value", e);
            return false;
        }
    }

    /**
     * Gets whether the given {@code type} is a Sling adapter for the given adaptable class
     * @param type         Type of injectable
     * @param modelFactory {@link ModelFactory} instance
     * @param ofAdaptable  Class of the adaptable object
     * @return True or false
     */
    public static boolean isSlingAdapter(
        @Nonnull Class<?> type,
        @Nonnull ModelFactory modelFactory,
        @Nonnull Class<?> ofAdaptable) {
        if (!modelFactory.isModelClass(type)) {
            return false;
        }
        return ArrayUtils.contains(
            type.getAnnotation(Model.class).adaptables(),
            ofAdaptable);
    }
}
