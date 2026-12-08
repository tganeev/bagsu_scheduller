package com.wol.backend.repository;

import com.wol.backend.entity.RoleAccess;
import com.wol.backend.entity.SystemSection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoleAccessRepository extends JpaRepository<RoleAccess, UUID> {
    List<RoleAccess> findByRoleId(UUID roleId);
    Optional<RoleAccess> findByRoleIdAndSection(UUID roleId, SystemSection section);
    long countByRoleId(UUID roleId);
}
