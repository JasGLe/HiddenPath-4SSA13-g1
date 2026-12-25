
package com.hiddenpath.apigateway.config;

import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

public class ExperienceWeightedLoadBalancerConfig {

    @Bean
    ServiceInstanceListSupplier weightedServiceInstanceListSupplier(
            ConfigurableApplicationContext context) {

        return ServiceInstanceListSupplier.builder()
                .withDiscoveryClient()
                .withWeighted()
                // No withCaching() for experience: the list is read on each call from the Eureka
                // client's in-memory registry (no network call). With the 35 s cache on top of the
                // registry refresh, a redeployed instance got no traffic (and a gone one still did)
                // for more than a minute.
                .build(context);
    }
}
