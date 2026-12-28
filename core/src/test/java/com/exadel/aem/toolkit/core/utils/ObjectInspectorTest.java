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

import java.util.Collections;
import java.util.List;

import org.apache.commons.lang3.reflect.TypeUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.factory.ModelFactory;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ObjectInspectorTest {

    @Test
    public void shouldDetectEmptyObjects() {
        assertTrue(ObjectInspector.isEmpty(null));

        assertTrue(ObjectInspector.isEmpty(new Object[0]));
        assertFalse(ObjectInspector.isEmpty(new Object[]{"value"}));
        assertTrue(ObjectInspector.isEmpty(new int[0]));
        assertFalse(ObjectInspector.isEmpty(new int[]{42}));

        assertTrue(ObjectInspector.isEmpty(Collections.emptyList()));
        assertFalse(ObjectInspector.isEmpty(Collections.singletonList("value")));
        assertTrue(ObjectInspector.isEmpty(Collections.emptyMap()));
        assertFalse(ObjectInspector.isEmpty(Collections.singletonMap("key", "value")));

        assertFalse(ObjectInspector.isEmpty(""));
        assertFalse(ObjectInspector.isEmpty("value"));
        assertFalse(ObjectInspector.isEmpty(42));
    }

    @Test
    public void shouldRecognizeJsonStrings() {
        assertTrue(ObjectInspector.isJson("{\"key\":\"value\"}"));
        assertTrue(ObjectInspector.isJson("[1, 2, 3]"));

        assertFalse(ObjectInspector.isJson("not a JSON"));
        assertFalse(ObjectInspector.isJson("{\"key\":}"));
        assertFalse(ObjectInspector.isJson(null));
        assertFalse(ObjectInspector.isJson(""));
        assertFalse(ObjectInspector.isJson("   "));
    }

    @Test
    public void shouldResolveRawType() {
        assertEquals(List.class, ObjectInspector.getRawType(TypeUtils.parameterize(List.class, String.class)));
        assertEquals(String.class, ObjectInspector.getRawType(String.class));
        assertNull(ObjectInspector.getRawType(TypeUtils.wildcardType().build()));
        assertNull(ObjectInspector.getRawType(null));
    }

    @Test
    public void shouldDetectSlingAdapters() {
        ModelFactory requestModelFactory = newModelFactoryFor(RequestAdaptableModel.class);
        assertTrue(ObjectInspector.isSlingAdapter(
            RequestAdaptableModel.class,
            requestModelFactory,
            SlingHttpServletRequest.class));
        assertFalse(ObjectInspector.isSlingAdapter(
            RequestAdaptableModel.class,
            requestModelFactory,
            Resource.class));

        ModelFactory resourceModelFactory = newModelFactoryFor(ResourceAdaptableModel.class);
        assertFalse(ObjectInspector.isSlingAdapter(
            ResourceAdaptableModel.class,
            resourceModelFactory,
            SlingHttpServletRequest.class));

        ModelFactory multiAdaptableModelFactory = newModelFactoryFor(MultiAdaptableModel.class);
        assertTrue(ObjectInspector.isSlingAdapter(
            MultiAdaptableModel.class,
            multiAdaptableModelFactory,
            SlingHttpServletRequest.class));
        assertTrue(ObjectInspector.isSlingAdapter(
            MultiAdaptableModel.class,
            multiAdaptableModelFactory,
            Resource.class));

        ModelFactory nonModelFactory = Mockito.mock(ModelFactory.class);
        assertFalse(ObjectInspector.isSlingAdapter(
            PlainClass.class,
            nonModelFactory,
            SlingHttpServletRequest.class));
    }

    private static ModelFactory newModelFactoryFor(Class<?>... modelClasses) {
        ModelFactory modelFactory = Mockito.mock(ModelFactory.class);
        for (Class<?> modelClass : modelClasses) {
            Mockito.when(modelFactory.isModelClass(modelClass)).thenReturn(true);
        }
        return modelFactory;
    }

    @Model(adaptables = SlingHttpServletRequest.class)
    public static class RequestAdaptableModel {
    }

    @Model(adaptables = Resource.class)
    public static class ResourceAdaptableModel {
    }

    @Model(adaptables = {SlingHttpServletRequest.class, Resource.class})
    public static class MultiAdaptableModel {
    }

    private static class PlainClass {
    }
}
