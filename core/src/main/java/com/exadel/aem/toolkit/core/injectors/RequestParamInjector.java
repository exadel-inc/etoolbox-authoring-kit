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
import javax.annotation.Nonnull;

import org.apache.commons.lang3.ClassUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.request.RequestParameter;
import org.apache.sling.api.request.RequestParameterMap;
import org.apache.sling.models.spi.Injector;
import org.apache.sling.models.spi.injectorspecific.StaticInjectAnnotationProcessorFactory;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;

import com.exadel.aem.toolkit.api.annotations.injectors.RequestParam;
import com.exadel.aem.toolkit.core.injectors.utils.AdaptationUtil;
import com.exadel.aem.toolkit.core.injectors.utils.CastUtil;
import com.exadel.aem.toolkit.core.injectors.utils.MultiValueTypeUtil;

/**
 * Provides injecting into a Sling model the value of an HTTP request parameter (multiple parameters) obtained
 * via a {@code SlingHttpServletRequest} object
 * @see RequestParam
 * @see BaseInjector
 */
@Component(
    service = {Injector.class, StaticInjectAnnotationProcessorFactory.class},
    property = Constants.SERVICE_RANKING + ":Integer=" + BaseInjector.SERVICE_RANKING)
public class RequestParamInjector extends DefaultAwareInjector<RequestParam> {

    public static final String NAME = "eak-request-parameter-injector";

    /**
     * Retrieves the name of the current instance
     * @return String value
     * @see Injector
     */
    @Nonnull
    @Override
    public String getName() {
        return NAME;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public RequestParam getManagedAnnotation(AnnotatedElement element) {
        return element.getDeclaredAnnotation(RequestParam.class);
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
        RequestParam annotation) {

        SlingHttpServletRequest request = AdaptationUtil.getRequest(adaptable);
        if (request == null) {
            return Injectable.EMPTY;
        }
        return getValue(request, annotation.name().isEmpty() ? name : annotation.name(), type);
    }

    /**
     * Extracts a parameter value from the given {@link SlingHttpServletRequest} object and casts it to the given type
     * @param request A {@code SlingHttpServletRequest} instance
     * @param name    Name of the parameter
     * @param type    Type of the returned value
     * @return A non-null {@link Injectable} instance
     */
    Injectable getValue(SlingHttpServletRequest request, String name, Type type) {
        if (RequestParameter.class.equals(type) || Object.class.equals(type)) {
            return Injectable.of(request.getRequestParameter(name));
        } else if (MultiValueTypeUtil.isArrayOfType(type, RequestParameter.class)) {
            return Injectable.of(request.getRequestParameters(name));
        } else if (MultiValueTypeUtil.isSupportedCollectionOfType(type, RequestParameter.class, false)) {
            return CastUtil.toType(request.getRequestParameterList(), type);
        } else if (RequestParameterMap.class.equals(type)) {
            return Injectable.of(request.getRequestParameterMap());
        }

        Class<?> elementType = MultiValueTypeUtil.getElementType(type);
        if (ClassUtils.isPrimitiveOrWrapper(elementType) || ClassUtils.isAssignable(elementType, String.class)) {
            return CastUtil.toType(getRequestParameterValues(request, name), type);
        }

        return Injectable.EMPTY;
    }

    /**
     * Retrieves query parameter(-s) by the given name extracted from the current Sling request
     * @param request {@code SlingHttpServletRequest} instance
     * @param name    The parameter name to filter the request parameters with
     * @return A non-null string array (can be empty)
     */
    private String[] getRequestParameterValues(SlingHttpServletRequest request, String name) {
        return request
            .getRequestParameterList()
            .stream()
            .filter(requestParameter -> StringUtils.equals(name, requestParameter.getName()))
            .map(RequestParameter::getString)
            .filter(StringUtils::isNotEmpty)
            .toArray(String[]::new);
    }
}
