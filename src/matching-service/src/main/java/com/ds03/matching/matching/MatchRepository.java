package com.ds03.matching.matching;
import java.util.*; import org.springframework.data.jpa.repository.JpaRepository;
public interface MatchRepository extends JpaRepository<MatchAssignment,UUID>{boolean existsByEventId(UUID eventId);}
