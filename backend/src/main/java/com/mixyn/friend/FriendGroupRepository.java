package com.mixyn.friend;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FriendGroupRepository extends JpaRepository<FriendGroup, Long> {

    List<FriendGroup> findByOwnerIdOrderByCreatedAt(Long ownerId);
}
