package com.mixyn.friend;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/** A user's own list of some of their friends. */
@Entity
@Table(name = "friend_groups")
public class FriendGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(name = "avatar_file")
    private String avatarFile;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "friend_group_members", joinColumns = @JoinColumn(name = "group_id"))
    @Column(name = "user_id", nullable = false)
    private Set<Long> memberIds = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected FriendGroup() {
    }

    FriendGroup(Long ownerId) {
        this.ownerId = ownerId;
    }

    Long getId() {
        return id;
    }

    Long getOwnerId() {
        return ownerId;
    }

    String getName() {
        return name;
    }

    String getAvatarFile() {
        return avatarFile;
    }

    void setAvatarFile(String avatarFile) {
        this.avatarFile = avatarFile;
    }

    Set<Long> getMemberIds() {
        return memberIds;
    }

    void change(String name, Set<Long> members) {
        this.name = name;
        memberIds.clear();
        memberIds.addAll(members);
    }
}
