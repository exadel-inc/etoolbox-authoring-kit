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

import java.lang.reflect.InvocationTargetException;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Creates object instances and aggregates
 * <p><u>Note</u>: This class is not a part of the public API and is subject to change. Do not use it in your own
 * code</p>
 */
public class ObjectFactory {

    private static final Logger LOG = LoggerFactory.getLogger(ObjectFactory.class);

    /**
     * Default (instantiation-blocking) constructor
     */
    private ObjectFactory() {
    }

    /**
     * Creates an empty typed array for the given JCR type hint
     * @param type A nullable JCR type hint value, such as {@code Long[]}
     * @return A new empty array of the matching type, or {@code null} if the type hint is missing or not supported
     */
    @Nullable
    public static Object newArray(@Nullable String type) {
        if (StringUtils.isEmpty(type)) {
            return null;
        }
        switch (type) {
            case "String[]":
                return new String[0];
            case "Long[]":
                return new Long[0];
            case "Double[]":
                return new Double[0];
            case "Boolean[]":
                return new Boolean[0];
            default:
                return null;
        }
    }

    /**
     * Creates a new instance of the given class using its no-argument constructor. If the creation fails, logs an error
     * and returns {@code null} instead of throwing an exception
     * @param type A non-null class to instantiate
     * @param <T>  The type of the created instance
     * @return A new instance of the given class, or {@code null} if the creation or initialization failed
     */
    @Nullable
    public static <T> T newObject(@Nonnull Class<? extends T> type) {
        try {
            return type.getConstructor().newInstance();
        } catch (InstantiationException
                 | IllegalAccessException
                 | InvocationTargetException
                 | NoSuchMethodException ex) {
            LOG.error("Could not initialize object {}", type.getName(), ex);
        }
        return null;
    }
}
