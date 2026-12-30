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
package com.exadel.aem.toolkit.core.configurator.servlets.form;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import org.apache.commons.collections.IteratorUtils;
import org.apache.sling.api.resource.PersistenceException;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.testing.mock.sling.ResourceResolverType;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.MockitoJUnitRunner;
import org.osgi.service.metatype.AttributeDefinition;
import com.adobe.granite.ui.components.ds.DataSource;
import io.wcm.testing.mock.aem.junit.AemContext;
import static junitx.framework.Assert.assertEquals;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.exadel.aem.toolkit.api.annotations.meta.ResourceTypes;
import com.exadel.aem.toolkit.core.AemContextFactory;
import com.exadel.aem.toolkit.core.CoreConstants;
import com.exadel.aem.toolkit.core.configurator.ConfiguratorConstants;
import com.exadel.aem.toolkit.core.configurator.models.internal.ConfigAttribute;
import com.exadel.aem.toolkit.core.configurator.models.internal.ConfigDefinition;

@RunWith(MockitoJUnitRunner.class)
public class FieldUtilTest {

    @Rule
    public AemContext context = AemContextFactory.newInstance(ResourceResolverType.JCR_OAK);

    @Mock
    private ConfigDefinition configDefinition;

    @Mock
    private AttributeDefinition textAttributeDefinition;

    @Mock
    private AttributeDefinition checkboxAttributeDefinition;

    @Mock
    private AttributeDefinition selectAttributeDefinition;

    @Mock
    private AttributeDefinition multiValueAttributeDefinition;

    private ConfigAttribute textAttribute;
    private ConfigAttribute checkboxAttribute;
    private ConfigAttribute selectAttribute;
    private ConfigAttribute multiValueAttribute;

    @Before
    public void setUp() throws PersistenceException {
        Resource resource = context.create().resource("/content/test");
        context.resourceResolver().commit();
        context.request().setResource(resource);

        Mockito.when(textAttributeDefinition.getID()).thenReturn("textField");
        Mockito.when(textAttributeDefinition.getName()).thenReturn("Text Field");
        Mockito.when(textAttributeDefinition.getDescription()).thenReturn("A text field description");
        Mockito.when(textAttributeDefinition.getType()).thenReturn(AttributeDefinition.STRING);
        Mockito.when(textAttributeDefinition.getCardinality()).thenReturn(0);
        Mockito.when(textAttributeDefinition.getOptionValues()).thenReturn(null);
        textAttribute = new ConfigAttribute(textAttributeDefinition, "test value");

        Mockito.when(checkboxAttributeDefinition.getID()).thenReturn("checkboxField");
        Mockito.when(checkboxAttributeDefinition.getName()).thenReturn("Checkbox Field");
        Mockito.when(checkboxAttributeDefinition.getType()).thenReturn(AttributeDefinition.BOOLEAN);
        Mockito.when(checkboxAttributeDefinition.getCardinality()).thenReturn(0);
        Mockito.when(checkboxAttributeDefinition.getOptionValues()).thenReturn(null);
        checkboxAttribute = new ConfigAttribute(checkboxAttributeDefinition, true);

        Mockito.when(selectAttributeDefinition.getID()).thenReturn("selectField");
        Mockito.when(selectAttributeDefinition.getName()).thenReturn("Select Field");
        Mockito.when(selectAttributeDefinition.getCardinality()).thenReturn(0);
        Mockito.when(selectAttributeDefinition.getOptionValues()).thenReturn(new String[]{"option1", "option2", "option3"});
        Mockito.when(selectAttributeDefinition.getOptionLabels()).thenReturn(new String[]{"Option 1", "Option 2", "Option 3"});
        selectAttribute = new ConfigAttribute(selectAttributeDefinition, "option1");

        Mockito.when(multiValueAttributeDefinition.getID()).thenReturn("multiValueField");
        Mockito.when(multiValueAttributeDefinition.getName()).thenReturn("Multi Value Field");
        Mockito.when(multiValueAttributeDefinition.getType()).thenReturn(AttributeDefinition.STRING);
        Mockito.when(multiValueAttributeDefinition.getCardinality()).thenReturn(Integer.MAX_VALUE);
        Mockito.when(multiValueAttributeDefinition.getOptionValues()).thenReturn(null);
        multiValueAttribute = new ConfigAttribute(multiValueAttributeDefinition, new String[]{"value1", "value2"});

        Mockito.when(configDefinition.getName()).thenReturn("Test Configuration");
        Mockito.when(configDefinition.getDescription()).thenReturn("Test configuration description");
        Mockito.when(configDefinition.isFactoryInstance()).thenReturn(false);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void shouldHandleAttributes() {
        AttributeDefinition multiSelectDefinition = Mockito.mock(AttributeDefinition.class);
        Mockito.when(multiSelectDefinition.getID()).thenReturn("multiSelectField");
        Mockito.when(multiSelectDefinition.getName()).thenReturn("Multi Select Field");
        Mockito.when(multiSelectDefinition.getType()).thenReturn(AttributeDefinition.STRING);
        Mockito.when(multiSelectDefinition.getCardinality()).thenReturn(Integer.MAX_VALUE);
        Mockito.when(multiSelectDefinition.getOptionValues())
            .thenReturn(new String[]{"option1", "option2", "option3"});
        Mockito.when(multiSelectDefinition.getOptionLabels())
            .thenReturn(new String[]{"Option 1", "Option 2", "Option 3"});
        ConfigAttribute multiSelectAttribute = new ConfigAttribute(
            multiSelectDefinition,
            new String[]{"option1", "option2"});

        Mockito.when(configDefinition.getAttributes())
            .thenReturn(Arrays.asList(
                textAttribute,
                checkboxAttribute,
                selectAttribute,
                multiValueAttribute,
                multiSelectAttribute));

        FieldUtil.processRequest(context.request(), configDefinition);

        DataSource dataSource = (DataSource) context.request().getAttribute(DataSource.class.getName());
        assertNotNull(dataSource);
        assertRequiredResourcesPresent(dataSource);

        List<Resource> resources = (List<Resource>) IteratorUtils.toList(dataSource.iterator());
        assertTrue(resources.stream().anyMatch(r -> ResourceTypes.TEXTFIELD.equals(r.getResourceType())));
        assertTrue(resources.stream().anyMatch(r -> ResourceTypes.CHECKBOX.equals(r.getResourceType())));
        assertTrue(resources.stream().anyMatch(r -> ResourceTypes.SELECT.equals(r.getResourceType())));
        assertTrue(resources.stream().anyMatch(r -> ResourceTypes.MULTIFIELD.equals(r.getResourceType())));
        assertTrue(resources.stream().anyMatch(r -> ResourceTypes.HIDDEN.equals(r.getResourceType())
            && ("./data/textField@DefaultValue").equals(r.getValueMap().get(CoreConstants.PN_NAME, String.class))
            && ConfiguratorConstants.VALUE_EMPTY.equals(r.getValueMap().get(CoreConstants.PN_VALUE, String.class))));
        assertHiddenFieldPresent(resources, "./data/multiValueField@Delete", "true");
        assertHiddenFieldPresent(resources, "./data/multiValueField$typehint$", "String[]");

        Resource singleSelect = resources.stream()
            .filter(r -> ResourceTypes.SELECT.equals(r.getResourceType()))
            .filter(r -> "./data/selectField".equals(r.getValueMap().get(CoreConstants.PN_NAME, String.class)))
            .findFirst()
            .orElse(null);
        assertNotNull(singleSelect);
        assertSelectOptions(singleSelect);

        Resource multiSelect = resources.stream()
            .filter(r -> ResourceTypes.MULTIFIELD.equals(r.getResourceType()))
            .map(r -> r.getChild("field"))
            .filter(Objects::nonNull)
            .filter(r -> "./data/multiSelectField".equals(r.getValueMap().get(CoreConstants.PN_NAME, String.class)))
            .findFirst()
            .orElse(null);
        assertNotNull(multiSelect);
        assertEquals(ResourceTypes.SELECT, multiSelect.getResourceType());
        assertSelectOptions(multiSelect);
    }

    @Test
    public void shouldGenerateBooleanArrayField() {
        AttributeDefinition booleanArrayDefinition = Mockito.mock(AttributeDefinition.class);
        Mockito.when(booleanArrayDefinition.getID()).thenReturn("booleanArray");
        Mockito.when(booleanArrayDefinition.getName()).thenReturn("Boolean Array");
        Mockito.when(booleanArrayDefinition.getType()).thenReturn(AttributeDefinition.BOOLEAN);
        Mockito.when(booleanArrayDefinition.getCardinality()).thenReturn(Integer.MAX_VALUE);
        Mockito.when(booleanArrayDefinition.getOptionValues()).thenReturn(null);
        ConfigAttribute booleanArrayAttribute = new ConfigAttribute(
            booleanArrayDefinition,
            new Boolean[]{true, true, false, true});
        Mockito.when(configDefinition.getAttributes()).thenReturn(Collections.singletonList(booleanArrayAttribute));

        FieldUtil.processRequest(context.request(), configDefinition);

        DataSource dataSource = (DataSource) context.request().getAttribute(DataSource.class.getName());
        assertNotNull(dataSource);
        List<Resource> resources = getResources(dataSource);
        Resource multifield = resources.stream()
            .filter(res -> ResourceTypes.MULTIFIELD.equals(res.getResourceType()))
            .findFirst()
            .orElse(null);
        assertNotNull(multifield);
        Resource nestedField = multifield.getChild("field");
        assertNotNull(nestedField);
        assertEquals(ResourceTypes.CHECKBOX, nestedField.getResourceType());
        ValueMap nestedFieldProperties = nestedField.getValueMap();
        assertEquals("./data/booleanArray", nestedFieldProperties.get(CoreConstants.PN_NAME, String.class));
        assertEquals("true", nestedFieldProperties.get(CoreConstants.PN_VALUE, String.class));
        assertEquals("false", nestedFieldProperties.get("uncheckedValue", String.class));
        assertHiddenFieldPresent(resources, "./data/booleanArray@TypeHint", "Boolean[]");
        assertHiddenFieldPresent(resources, "./data/booleanArray@IgnoreBlanks", "true");
        assertHiddenFieldPresent(resources, "./data/booleanArray@Delete", "true");
        assertHiddenFieldPresent(resources, "./data/booleanArray$typehint$", "Boolean[]");
    }

    @Test
    public void shouldHandleEmptyAttributes() {
        Mockito.when(configDefinition.getAttributes()).thenReturn(Collections.emptyList());

        FieldUtil.processRequest(context.request(), configDefinition);

        DataSource dataSource = (DataSource) context.request().getAttribute(DataSource.class.getName());
        assertNotNull(dataSource);
        assertRequiredResourcesPresent(dataSource);
    }

    @Test
    public void shouldSkipNameHintAttribute() {
        AttributeDefinition nameHintDefinition = Mockito.mock(AttributeDefinition.class);
        Mockito.when(nameHintDefinition.getID()).thenReturn("webconsole.configurationFactory.nameHint");
        ConfigAttribute nameHintAttribute = new ConfigAttribute(nameHintDefinition, "hint value");

        Mockito.when(configDefinition.getAttributes()).thenReturn(
            Arrays.asList(nameHintAttribute, textAttribute));

        FieldUtil.processRequest(context.request(), configDefinition);

        DataSource dataSource = (DataSource) context.request().getAttribute(DataSource.class.getName());
        assertNotNull(dataSource);
        assertTrue(dataSource.iterator().hasNext());
    }


    @SuppressWarnings("unchecked")
    private List<Resource> getResources(DataSource dataSource) {
        return (List<Resource>) IteratorUtils.toList(dataSource.iterator());
    }

    private void assertSelectOptions(Resource select) {
        Resource items = select.getChild("items");
        assertNotNull(items);
        for (int i = 1; i <= 3; i++) {
            String value = "option" + i;
            Resource option = items.getChild(value);
            assertNotNull(option);
            ValueMap optionProperties = option.getValueMap();
            assertEquals("Option " + i, optionProperties.get(CoreConstants.PN_TEXT, String.class));
            assertEquals(value, optionProperties.get(CoreConstants.PN_VALUE, String.class));
            assertEquals(
                select.getPath() + "/items/" + value,
                option.getPath());
        }
    }

    private void assertHiddenFieldPresent(List<Resource> resources, String name, String value) {
        boolean present = resources.stream().anyMatch(res -> ResourceTypes.HIDDEN.equals(res.getResourceType())
            && name.equals(res.getValueMap().get(CoreConstants.PN_NAME, String.class))
            && value.equals(res.getValueMap().get(CoreConstants.PN_VALUE, String.class)));
        assertTrue(present);
    }

    private void assertRequiredResourcesPresent(DataSource dataSource) {
        List<Resource> resources = getResources(dataSource);

        assertEquals(ResourceTypes.HEADING, resources.get(0).getResourceType());
        assertEquals(ResourceTypes.TEXT, resources.get(1).getResourceType());

        String[] hiddenFieldValues = resources.stream()
            .filter(res -> ResourceTypes.HIDDEN.equals(res.getResourceType()))
            .filter(res -> res.getValueMap().get(CoreConstants.PN_NAME, String.class) != null)
            .map(res -> res.getValueMap().get(CoreConstants.PN_NAME, String.class)
                + "=" + res.getValueMap().get(CoreConstants.PN_VALUE, String.class))
            .filter(str -> !str.contains(CoreConstants.SEPARATOR_AT))
            .filter(str -> !str.contains(ConfiguratorConstants.SUFFIX_TYPE_HINT))
            .toArray(String[]::new);
        assertArrayEquals(
            new String[]{
                "./jcr:primaryType=nt:unstructured",
                "./data/jcr:primaryType=nt:unstructured",
                "./apply=true",
                "./sling:resourceType=/bin/etoolbox/authoring-kit/config"
            },
            hiddenFieldValues);
    }
}
