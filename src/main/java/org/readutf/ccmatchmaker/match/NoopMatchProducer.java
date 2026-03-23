package org.readutf.ccmatchmaker.match;

import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jspecify.annotations.Nullable;
import org.readutf.ccmatchmaker.queue.Gamemode;
import org.readutf.ccmatchmaker.queue.QueueEntry;

import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@ApplicationScoped
public class NoopMatchProducer implements MatchProducer{
    
    @Inject
    MeterRegistry meterRegistry;
    
    private final Map<String, DistributionSummary> ratingSpreadMetrics = new ConcurrentHashMap<>();
    
    @Override
    public Match findMatch(String queueName, List<QueueEntry> teams) {
        Match match = new Match(UUID.randomUUID(), queueName, teams, System.currentTimeMillis());
        
        // Record rating spread metric if registry is available
        if (meterRegistry != null) {
            IntSummaryStatistics ratingStats = teams.stream()
                    .mapToInt(QueueEntry::rating)
                    .summaryStatistics();
            int ratingSpread = ratingStats.getMax() - ratingStats.getMin();
            
            // Get or create the DistributionSummary for this queue
            DistributionSummary metric = ratingSpreadMetrics.computeIfAbsent(queueName, 
                queueKey -> DistributionSummary.builder("match.rating_spread")
                        .tag("queue_name", queueKey)
                        .description("Rating difference between highest and lowest rated teams in a match")
                        .baseUnit("rating_points")
                        .serviceLevelObjectives(50, 100, 200, 300)
                        .register(meterRegistry)
            );
            
            metric.record(ratingSpread);
        }
        
        return match;
    }
}
