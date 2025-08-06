package me.whitehatd.aquila.queue.bridge.guild;

import gg.supervisor.core.annotation.Component;
import gg.supervisor.core.repository.sql.SQLRepository;

@Component
public interface GuildRepository extends SQLRepository<Guild> { }
