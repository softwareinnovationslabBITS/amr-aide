package com.aide.ingestion.controller;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.aide.ingestion.dto.RefineMappingRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

class IngestionRefinementAuthorizationTest {
    private final IngestionStudioController target = mock(IngestionStudioController.class);

    private IngestionStudioController securedController(String role) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        "reviewer", null, AuthorityUtils.createAuthorityList(role)));
        ProxyFactory factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvisor(AuthorizationManagerBeforeMethodInterceptor.preAuthorize());
        return (IngestionStudioController) factory.getProxy();
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void viewerCannotInvokeRefinement() {
        var controller = securedController("ROLE_VIEWER");
        assertThrows(AccessDeniedException.class,
                () -> controller.refineMapping(new RefineMappingRequest()));
        verifyNoInteractions(target);
    }

    @Test
    void administratorCanInvokeRefinement() {
        var request = new RefineMappingRequest();
        securedController("ROLE_ADMIN").refineMapping(request);
        verify(target).refineMapping(request);
    }
}
