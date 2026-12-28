package com.vezir.locationalarm.domain.repository;

import com.vezir.locationalarm.domain.model.AlarmTarget;
import java.util.List;

public interface AlarmRepository {
    List<AlarmTarget> getAllTargets();
    List<AlarmTarget> getActiveTargets();
    AlarmTarget getTargetById(long id);
    long saveTarget(AlarmTarget target);
    void setTargetActive(long id, boolean active);
    void deleteTarget(long id);
    void replaceAllTargets(List<AlarmTarget> targets);
}
