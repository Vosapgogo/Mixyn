package com.mixyn.outfit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One message of a chat: the user's, or the stylist's answer with what it showed (outfits as JSON of
 * their item ids, pieces as comma-separated ids).
 */
@Entity
@Table(name = "chat_messages")
public class ChatMessage {

    static final String USER = "user";
    static final String STYLIST = "stylist";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chat_id", nullable = false)
    private Long chatId;

    @Column(nullable = false, length = 10)
    private String role;

    @Column(nullable = false, length = 700)
    private String text;

    @Column(name = "off_topic", nullable = false)
    private boolean offTopic;

    @Column(columnDefinition = "text")
    private String looks;

    @Column(name = "item_ids")
    private String itemIds;

    protected ChatMessage() {
    }

    ChatMessage(Long chatId, String role, String text, boolean offTopic, String looks, String itemIds) {
        this.chatId = chatId;
        this.role = role;
        this.text = text;
        this.offTopic = offTopic;
        this.looks = looks;
        this.itemIds = itemIds;
    }

    public String getRole() {
        return role;
    }

    public String getText() {
        return text;
    }

    public boolean isOffTopic() {
        return offTopic;
    }

    public String getLooks() {
        return looks;
    }

    public String getItemIds() {
        return itemIds;
    }
}
