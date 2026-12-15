package com.hiddenpath.apigateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** On a retry the replica that just failed is skipped; a first attempt is a plain random choice. */
class RetryAwareRandomLoadBalancerTest {

    private final ServiceInstance replica1 =
            new DefaultServiceInstance("user-reputation:replica-1:8083", "USER-REPUTATION-SERVICE", "replica-1", 8083, false);
    private final ServiceInstance replica2 =
            new DefaultServiceInstance("user-reputation:replica-2:8083", "USER-REPUTATION-SERVICE", "replica-2", 8083, false);

    @Test
    void retry_alwaysPicksTheOtherReplica() {
        for (int i = 0; i < 50; i++) {
            assertThat(RetryAwareRandomLoadBalancer.choose(List.of(replica1, replica2), replica1).getServer())
                    .isEqualTo(replica2);
            assertThat(RetryAwareRandomLoadBalancer.choose(List.of(replica1, replica2), replica2).getServer())
                    .isEqualTo(replica1);
        }
    }

    @Test
    void firstAttempt_usesBothReplicas() {
        long onReplica1 = java.util.stream.IntStream.range(0, 200)
                .filter(i -> RetryAwareRandomLoadBalancer.choose(List.of(replica1, replica2), null).getServer() == replica1)
                .count();
        assertThat(onReplica1).isBetween(40L, 160L);
    }

    @Test
    void onlyOneReplicaLeft_isStillChosen() {
        assertThat(RetryAwareRandomLoadBalancer.choose(List.of(replica1), replica1).getServer()).isEqualTo(replica1);
    }

    @Test
    void noReplica_emptyResponse() {
        assertThat(RetryAwareRandomLoadBalancer.choose(List.of(), null).hasServer()).isFalse();
    }
}
