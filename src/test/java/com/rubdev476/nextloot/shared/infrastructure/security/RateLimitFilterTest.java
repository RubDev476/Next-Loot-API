package com.rubdev476.nextloot.shared.infrastructure.security;

import com.rubdev476.nextloot.shared.infrastructure.web.ErrorResponseWriter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class RateLimitFilterTest {

    @Test
    void doFilter_returns429JsonWithRetryAfter_whenBucketExhausted() throws Exception {
        ErrorResponseWriter writer = new ErrorResponseWriter(new ObjectMapper());
        // General API capacity = 2, Auth capacity = 1
        RateLimitFilter filter = new RateLimitFilter(writer, 2, 1, 1, 1, 1, 1);
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/products");
            req.setRemoteAddr("198.51.100.10");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        // 3rd call from same IP exceeds capacity=2 -> 429
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("GET", "/api/v1/products");
        blockedReq.setRemoteAddr("198.51.100.10");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, chain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isEqualTo("60");
        assertThat(blockedRes.getContentAsString()).contains("límite de peticiones");
        verify(chain, times(2)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void doFilter_usesStricterIndependentBucket_forAuthRoutes() throws Exception {
        ErrorResponseWriter writer = new ErrorResponseWriter(new ObjectMapper());
        RateLimitFilter filter = new RateLimitFilter(writer, 5, 5, 1, 1, 1, 1);
        FilterChain chain = mock(FilterChain.class);

        // 1st auth call passes
        MockHttpServletRequest auth1 = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        auth1.setRemoteAddr("203.0.113.5");
        MockHttpServletResponse authRes1 = new MockHttpServletResponse();
        filter.doFilter(auth1, authRes1, chain);
        assertThat(authRes1.getStatus()).isEqualTo(200);

        // 2nd auth call is rate-limited (auth capacity = 1)
        MockHttpServletRequest auth2 = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        auth2.setRemoteAddr("203.0.113.5");
        MockHttpServletResponse authRes2 = new MockHttpServletResponse();
        filter.doFilter(auth2, authRes2, chain);
        assertThat(authRes2.getStatus()).isEqualTo(429);

        // General API route for the same IP still has its own separate bucket (capacity = 5)
        MockHttpServletRequest apiReq = new MockHttpServletRequest("GET", "/api/v1/products");
        apiReq.setRemoteAddr("203.0.113.5");
        MockHttpServletResponse apiRes = new MockHttpServletResponse();
        filter.doFilter(apiReq, apiRes, chain);
        assertThat(apiRes.getStatus()).isEqualTo(200);
    }

    @Test
    void shouldNotFilter_skipsOptionsPreflightAndNonApiRoutes() throws Exception {
        ErrorResponseWriter writer = new ErrorResponseWriter(new ObjectMapper());
        RateLimitFilter filter = new RateLimitFilter(writer, 1, 1, 1, 1, 1, 1);

        MockHttpServletRequest optionsReq = new MockHttpServletRequest("OPTIONS", "/api/v1/products");
        MockHttpServletRequest healthReq = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletRequest apiReq = new MockHttpServletRequest("GET", "/api/v1/products");

        assertThat(filter.shouldNotFilter(optionsReq)).isTrue();
        assertThat(filter.shouldNotFilter(healthReq)).isTrue();
        assertThat(filter.shouldNotFilter(apiReq)).isFalse();
    }
}
