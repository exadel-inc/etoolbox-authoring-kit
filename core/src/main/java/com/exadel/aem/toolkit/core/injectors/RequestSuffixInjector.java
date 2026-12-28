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
package com.exadel.aem.toolkit.core.injectors;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Type;
import java.util.Arrays;
import javax.annotation.Nonnull;

import org.apache.commons.lang3.ClassUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.spi.Injector;
import org.apache.sling.models.spi.injectorspecific.StaticInjectAnnotationProcessorFactory;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;

import com.exadel.aem.toolkit.api.annotations.injectors.RequestSuffix;
import com.exadel.aem.toolkit.core.injectors.utils.AdaptationUtil;
import com.exadel.aem.toolkit.core.injectors.utils.CastUtil;
import com.exadel.aem.toolkit.core.injectors.utils.MultiValueTypeUtil;

/**
 * Provides injecting into a Sling model the value of the {@code suffix} or {@code suffixResource} properties of the
 * {@link SlingHttpServletRequest} obtained via {@link org.apache.sling.api.request.RequestPathInfo}
 * @see RequestSuffix
 * @see BaseInjector
 */
@Component(
    service = {Injector.class, StaticInjectAnnotationProcessorFactory.class},
    property = Constants.SERVICE_RANKING + ":Integer=" + BaseInjector.SERVICE_RANKING)
public class RequestSuffixInjector extends DefaultAwareInjector<RequestSuffix> {

    public static final String NAME = "eak-request-suffix-injector";

    /**
     * Retrieves the name of the current instance
     * @return String value
     * @see Injector
     */
    @Override
    @Nonnull
    public String getName() {
        return NAME;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public RequestSuffix getManagedAnnotation(AnnotatedElement element) {
        return element.getDeclaredAnnotation(RequestSuffix.class);
    }

    /**
     * {@inheritDoc}
     */
    @Nonnull
    @Override
    public Injectable getValue(
        Object adaptable,
        String name,
        Type type,
        RequestSuffix annotation) {

        SlingHttpServletRequest request = AdaptationUtil.getRequest(adaptable);
        if (request == null) {
            return Injectable.EMPTY;
        }
        return Injectable.of(getValue(request, type));
    }

    /**
     * Extracts a suffix from the given {@link SlingHttpServletRequest} object and casts it to the given type
     * @param request A {@code SlingHttpServletRequest} instance
     * @param type    Type of the returned value
     * @return A nullable value
     */
    Object getValue(SlingHttpServletRequest request, Type type) {
        if (Resource.class.equals(type)
            || (!Object.class.equals(MultiValueTypeUtil.getElementType(type))
                && isCollectionOrArrayAccepting(type, Resource.class))) {
            Resource suffixResource = request.getRequestPathInfo().getSuffixResource();
            return CastUtil.toType(suffixResource, type);
        }
        for (Class<?> allowedClass : Arrays.asList(String.class, Object.class)) {
            if (allowedClass.equals(type)
                || isCollectionOrArrayAccepting(type, allowedClass)) {
                return CastUtil.toType(request.getRequestPathInfo().getSuffix(), type);
            }
        }
        return null;
    }

    /**
     * Gets whether the provided {@code Type} is an array, {@code Collection}, {@code List}, or {@code Set} whose
     * elements can hold values of the given class
     * @param type      A non-null {@code Type} object
     * @param valueType A non-null {@code Class} object of the values to store
     * @return True or false
     */
    private static boolean isCollectionOrArrayAccepting(Type type, Class<?> valueType) {
        return MultiValueTypeUtil.isSupportedCollectionOrArrayOfType(
            type,
            elementType -> ClassUtils.isAssignable(valueType, elementType),
            true);
    }
}
