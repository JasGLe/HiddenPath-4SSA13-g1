package com.hiddenpath.apigateway.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultResponse;
import org.springframework.cloud.client.loadbalancer.EmptyResponse;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.RequestDataContext;
import org.springframework.cloud.client.loadbalancer.Response;
import org.springframework.cloud.loadbalancer.core.NoopServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ReactorServiceInstanceLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_LOADBALANCER_RESPONSE_ATTR;

/**
 * Random load balancer that, on a retry, picks another replica than the one that just failed.
 * <p>
 * The gateway's Retry filter runs the load balancer again for the same request. Spring Cloud's
 * RandomLoadBalancer would then pick the failed replica again one time out of two. The instance
 * chosen for the previous attempt is still in the exchange attributes
 * ({@code GATEWAY_LOADBALANCER_RESPONSE_ATTR}), so it is left out here when another one exists.
 * A first attempt has no previous instance: the choice is the usual random one.
 */
public class RetryAwareRandomLoadBalancer implements ReactorServiceInstanceLoadBalancer {

    private final ObjectProvider<ServiceInstanceListSupplier> supplierProvider;
    private final String serviceId;

    public RetryAwareRandomLoadBalancer(ObjectProvider<ServiceInstanceListSupplier> supplierProvider,
                                        String serviceId) {
        this.supplierProvider = supplierProvider;
        this.serviceId = serviceId;
    }

    @Override
    public Mono<Response<ServiceInstance>> choose(Request request) {
        ServiceInstanceListSupplier supplier =
                supplierProvider.getIfAvailable(NoopServiceInstanceListSupplier::new);
        ServiceInstance previous = previousInstance(request);
        return supplier.get(request).next().map(instances -> choose(instances, previous));
    }

    static Response<ServiceInstance> choose(List<ServiceInstance> instances, ServiceInstance previous) {
        if (instances.isEmpty()) {
            return new EmptyResponse();
        }
        List<ServiceInstance> candidates = instances;
        if (previous != null) {
            List<ServiceInstance> others = instances.stream().filter(i -> !sameInstance(i, previous)).toList();
            if (!others.isEmpty()) {
                candidates = others;
            }
        }
        return new DefaultResponse(candidates.get(ThreadLocalRandom.current().nextInt(candidates.size())));
    }

    private static ServiceInstance previousInstance(Request<?> request) {
        if (request.getContext() instanceof RequestDataContext ctx
                && ctx.getClientRequest() != null
                && ctx.getClientRequest().getAttributes() != null
                && ctx.getClientRequest().getAttributes().get(GATEWAY_LOADBALANCER_RESPONSE_ATTR)
                        instanceof Response<?> previous
                && previous.getServer() instanceof ServiceInstance instance) {
            return instance;
        }
        return null;
    }

    private static boolean sameInstance(ServiceInstance a, ServiceInstance b) {
        if (a.getInstanceId() != null && b.getInstanceId() != null) {
            return a.getInstanceId().equals(b.getInstanceId());
        }
        return Objects.equals(a.getHost(), b.getHost()) && a.getPort() == b.getPort();
    }
}
