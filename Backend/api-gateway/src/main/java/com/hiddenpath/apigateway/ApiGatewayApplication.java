
package com.hiddenpath.apigateway;

import com.hiddenpath.apigateway.config.UserReputationRandomLoadBalancerConfig;
import com.hiddenpath.apigateway.config.ExperienceWeightedLoadBalancerConfig;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;

@SpringBootApplication
@LoadBalancerClients({
        @LoadBalancerClient(
                name = "USER-REPUTATION-SERVICE",
                configuration = UserReputationRandomLoadBalancerConfig.class
        ),
        @LoadBalancerClient(
                name = "EXPERIENCE-SERVICE",
                configuration = ExperienceWeightedLoadBalancerConfig.class
        )
})
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
