package com.sentinel.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class ApiKeyFilterTest {

    @Test
    void rejectsProtectedRequestWithoutKey() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("local-test-secret");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/calls/evaluate");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void acceptsMatchingApiKeyHeader() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("local-test-secret");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/calls/evaluate");
        request.addHeader("X-API-Key", "local-test-secret");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }

    @Test
    void acceptsBearerTokenForMonitoringScrapes() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("local-test-secret");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/prometheus");
        request.addHeader("Authorization", "Bearer local-test-secret");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }

    @Test
    void healthEndpointRemainsAvailableWithoutKey() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter("local-test-secret");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/calls/health");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }
}
