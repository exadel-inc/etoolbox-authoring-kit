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
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ValueMap;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import com.day.cq.commons.jcr.JcrConstants;
import io.wcm.testing.mock.aem.junit.AemContext;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.exadel.aem.toolkit.core.AemContextFactory;
import com.exadel.aem.toolkit.core.CoreConstants;
import com.exadel.aem.toolkit.core.TestConstants;
import com.exadel.aem.toolkit.core.injectors.ChildInjectorTest;
import com.exadel.aem.toolkit.core.injectors.models.child.InjectedWithSelection;

public class FilteredResourceDecoratorTest {

    private static final String PREFIXED_JCR_TITLE = "jcr:" + InjectedWithSelection.PREFIX + "title";
    private static final String PREFIXED_VALUE = InjectedWithSelection.PREFIX + CoreConstants.PN_VALUE;

    @Rule
    public final AemContext context = AemContextFactory.newInstance();

    @Before
    public void beforeTest() {
        context.load().json(ChildInjectorTest.MODELS_RESOURCES_FOLDER, TestConstants.ROOT_RESOURCE);
        context.currentResource("/content/jcr:content/list/list_item_4");
    }

    @Test
    public void shouldReturnOriginalResourceWithoutFilters() {
        Resource base = context.request().getResource();
        String[][] filters = {{null, null}, {"", ""}, {null, ""}, {"", null}};
        for (String[] filter : filters) {
            Resource filtered = ResourceFactory.filter(base, filter[0], filter[1]);
            assertSame(base, filtered);
        }
    }

    @Test
    public void shouldFilterPropertiesByPrefix() {
        Resource base = context.request().getResource();
        Resource decorated = ResourceFactory.filter(base, InjectedWithSelection.PREFIX, null);

        assertNotSame(base, decorated);
        ValueMap valueMap = decorated.getValueMap();
        assertEquals(5, valueMap.size());
        assertEquals(JcrConstants.NT_UNSTRUCTURED, valueMap.get(JcrConstants.JCR_PRIMARYTYPE, String.class));
        assertEquals("alt_key4", valueMap.get(JcrConstants.JCR_TITLE, String.class));
        assertEquals("alt_value4", valueMap.get(CoreConstants.PN_VALUE, String.class));
        assertEquals("alt_key4_alt", valueMap.get(JcrConstants.JCR_TITLE + "_postfix", String.class));
        assertEquals("alt_value4_alt", valueMap.get(CoreConstants.PN_VALUE + "_postfix", String.class));
        assertSame(valueMap, decorated.getValueMap());
    }

    @Test
    public void shouldFilterPropertiesByPostfix() {
        Resource base = context.request().getResource();
        Resource decorated = ResourceFactory.filter(base, null, InjectedWithSelection.POSTFIX);

        ValueMap valueMap = decorated.getValueMap();
        assertEquals(5, valueMap.size());
        assertEquals(JcrConstants.NT_UNSTRUCTURED, valueMap.get(JcrConstants.JCR_PRIMARYTYPE, String.class));
        assertEquals("key4_alt", valueMap.get(JcrConstants.JCR_TITLE, String.class));
        assertEquals("value4_alt", valueMap.get(CoreConstants.PN_VALUE, String.class));
        assertEquals("alt_key4_alt", valueMap.get(PREFIXED_JCR_TITLE, String.class));
        assertEquals("alt_value4_alt", valueMap.get(PREFIXED_VALUE, String.class));
    }

    @Test
    public void shouldFilterPropertiesByPrefixAndPostfix() {
        Resource base = context.request().getResource();
        Resource decorated = ResourceFactory.filter(
            base,
            InjectedWithSelection.PREFIX,
            InjectedWithSelection.POSTFIX);

        ValueMap valueMap = decorated.getValueMap();
        assertEquals(3, valueMap.size());
        assertEquals(JcrConstants.NT_UNSTRUCTURED, valueMap.get(JcrConstants.JCR_PRIMARYTYPE, String.class));
        assertEquals("alt_key4_alt", valueMap.get(JcrConstants.JCR_TITLE, String.class));
        assertEquals("alt_value4_alt", valueMap.get(CoreConstants.PN_VALUE, String.class));
    }

    @Test
    public void shouldFilterChildrenByPrefixOrPostfix() {
        Resource base = context.request().getResource();
        Resource prefixed = ResourceFactory.filter(base, InjectedWithSelection.PREFIX, null);
        Resource postfixed = ResourceFactory.filter(base, null, InjectedWithSelection.POSTFIX);
        Resource prefixedAndPostfixed = ResourceFactory.filter(
            base,
            InjectedWithSelection.PREFIX,
            InjectedWithSelection.POSTFIX);
        Resource unmatched = ResourceFactory.filter(base, "absent_", null);

        assertTrue(prefixed.hasChildren());
        assertEquals(
            Arrays.asList("prefix_nested", "prefix_nested_postfix"),
            collectChildNames(prefixed));
        assertTrue(postfixed.hasChildren());
        assertEquals(
            Arrays.asList("nested_postfix", "prefix_nested_postfix"),
            collectChildNames(postfixed));
        assertTrue(prefixedAndPostfixed.hasChildren());
        assertEquals(
            Arrays.asList("prefix_nested_postfix"),
            collectChildNames(prefixedAndPostfixed));
        assertFalse(unmatched.hasChildren());
        assertEquals(0, collectChildNames(unmatched).size());
    }

    @Test
    public void shouldResolveFilteredChildren() {
        Resource base = context.request().getResource();
        Resource decorated = ResourceFactory.filter(
            base,
            InjectedWithSelection.PREFIX,
            InjectedWithSelection.POSTFIX);

        Resource parent = decorated.getChild(CoreConstants.PARENT_PATH);
        Resource pageContent = decorated.getChild("../..");
        Resource defaultChild = decorated.getChild("../../defaultChild");
        Resource nested = decorated.getChild("nested");
        Resource nestedByPath = decorated.getChild("nested/deeper_nested");
        Resource nestedByParentPath = decorated.getChild("../list_item_4/nested/deeper_nested");
        Resource nestedByAbsolutePath = decorated.getChild(base.getPath() + "/nested");
        Resource nestedByPrefixedAbsolutePath = decorated.getChild(
            base.getPath() + "/" + InjectedWithSelection.PREFIX + "nested" + InjectedWithSelection.POSTFIX);
        Resource nestedByPrefixedName = decorated.getChild(
            InjectedWithSelection.PREFIX + "nested" + InjectedWithSelection.POSTFIX);

        assertNotNull(parent);
        assertEquals("list", parent.getName());
        assertNotNull(pageContent);
        assertEquals(JcrConstants.JCR_CONTENT, pageContent.getName());
        assertNotNull(defaultChild);
        assertEquals(
            ChildInjectorTest.NESTED_RESOURCE_TITLE,
            defaultChild.getValueMap().get(JcrConstants.JCR_TITLE));
        assertNotNull(nested);
        assertEquals(
            ChildInjectorTest.NESTED_RESOURCE_TITLE,
            nested.getValueMap().get(CoreConstants.PN_TITLE));
        assertNotNull(nestedByPath);
        assertEquals(
            ChildInjectorTest.NESTED_RESOURCE_TITLE,
            nestedByPath.getValueMap().get(CoreConstants.PN_TITLE));
        assertNotNull(nestedByParentPath);
        assertEquals(
            ChildInjectorTest.NESTED_RESOURCE_TITLE,
            nestedByParentPath.getValueMap().get(CoreConstants.PN_TITLE));
        assertNotNull(nestedByAbsolutePath);
        assertEquals(
            ChildInjectorTest.NESTED_RESOURCE_TITLE,
            nestedByAbsolutePath.getValueMap().get(CoreConstants.PN_TITLE));
        assertNotNull(nestedByPrefixedAbsolutePath);
        assertEquals(
            ChildInjectorTest.NESTED_RESOURCE_TITLE,
            nestedByPrefixedAbsolutePath.getValueMap().get(CoreConstants.PN_TITLE));
        assertNotNull(nestedByPrefixedName);
        assertEquals(
            ChildInjectorTest.NESTED_RESOURCE_TITLE,
            nestedByPrefixedName.getValueMap().get(CoreConstants.PN_TITLE));
        assertNull(decorated.getChild("missing"));
    }

    @Test
    public void shouldDelegateResourceAccessors() {
        Resource base = context.request().getResource();
        Resource decorated = ResourceFactory.filter(
            base,
            InjectedWithSelection.PREFIX,
            InjectedWithSelection.POSTFIX);

        assertEquals(Objects.requireNonNull(base.getPath()), decorated.getPath());
        assertEquals(Objects.requireNonNull(base.getName()), decorated.getName());
        Resource baseParent = base.getParent();
        Resource decoratedParent = decorated.getParent();
        assertNotNull(baseParent);
        assertNotNull(decoratedParent);
        assertEquals(baseParent.getPath(), decoratedParent.getPath());
        assertEquals(Objects.requireNonNull(base.getResourceType()), decorated.getResourceType());
        assertEquals(base.getResourceSuperType(), decorated.getResourceSuperType());
        assertTrue(decorated.isResourceType(base.getResourceType()));
        assertFalse(decorated.isResourceType("acme/components/unknown"));
        assertSame(base.getResourceMetadata(), decorated.getResourceMetadata());
        assertSame(base.getResourceResolver(), decorated.getResourceResolver());
        assertSame(decorated.getValueMap(), decorated.adaptTo(ValueMap.class));
        assertNull(decorated.adaptTo(String.class));
    }

    @Test
    public void shouldKeepAllValuesForUnfilteredDecorator() {
        Resource base = context.request().getResource();
        Resource decorated = new FilteredResourceDecorator(base, null, null);

        assertEquals(base.getValueMap().entrySet(), decorated.getValueMap().entrySet());
        assertEquals(collectChildNames(base), collectChildNames(decorated));
        Resource nested = decorated.getChild("nested");
        assertNotNull(nested);
        assertEquals("Ignored", nested.getValueMap().get(CoreConstants.PN_TITLE));
    }

    private static List<String> collectChildNames(Resource resource) {
        return StreamSupport.stream(resource.getChildren().spliterator(), false)
            .map(Resource::getName)
            .collect(Collectors.toList());
    }
}
