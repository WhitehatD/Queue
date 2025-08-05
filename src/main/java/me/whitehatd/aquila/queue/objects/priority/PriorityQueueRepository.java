package me.whitehatd.aquila.queue.objects.priority;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.repository.sql.SQLRepository;

@Component
public interface PriorityQueueRepository extends SQLRepository<RankPriority> {
}
