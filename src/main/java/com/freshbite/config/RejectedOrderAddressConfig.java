package com.freshbite.config;

import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.webmvc.autoconfigure.error.DefaultErrorViewResolver;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorViewResolver;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.firewall.HttpStatusRequestRejectedHandler;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.web.servlet.ModelAndView;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * An order address that Spring Security's firewall refuses (for example with {@code ../} or an
 * encoded dot) gets the same "Order not found." 404 page as any other miss, so a refused address
 * never looks different from a wrong order number (F7 SC-002, R-8, SEC-4). Every other refused
 * address keeps the firewall's plain 400.
 */
@Configuration(proxyBeanMethods = false)
public class RejectedOrderAddressConfig {

    /** Request attribute set when a refused address was an order address. */
    static final String ORDER_ADDRESS_REFUSED = RejectedOrderAddressConfig.class.getName() + ".ORDER_ADDRESS_REFUSED";

    private static final List<String> ORDER_ADDRESSES = List.of("/orders/", "/account/orders/");

    static boolean isOrderAddress(String requestUri) {
        return requestUri != null && ORDER_ADDRESSES.stream().anyMatch(requestUri::startsWith);
    }

    /** Picked up by Spring Security for every filter chain. */
    @Bean
    RequestRejectedHandler requestRejectedHandler() {
        RequestRejectedHandler plain400 = new HttpStatusRequestRejectedHandler();
        return (request, response, refused) -> {
            if (isOrderAddress(request.getRequestURI())) {
                request.setAttribute(ORDER_ADDRESS_REFUSED, Boolean.TRUE);
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            plain400.handle(request, response, refused);
        };
    }

    /**
     * Spring Boot's own error view resolver (error/404.html and the others), plus one case: a refused
     * order address shows order/not-found. A plain {@link ErrorViewResolver} bean would switch Boot's
     * resolver off, so this one extends it.
     */
    @Bean
    DefaultErrorViewResolver errorViewResolver(ApplicationContext context, WebProperties webProperties) {
        return new DefaultErrorViewResolver(context, webProperties.getResources()) {
            @Override
            public ModelAndView resolveErrorView(HttpServletRequest request, HttpStatus status,
                    Map<String, Object> model) {
                if (status == HttpStatus.NOT_FOUND && Boolean.TRUE.equals(request.getAttribute(ORDER_ADDRESS_REFUSED))) {
                    return new ModelAndView("order/not-found", Map.of(), HttpStatus.NOT_FOUND);
                }
                return super.resolveErrorView(request, status, model);
            }
        };
    }
}
