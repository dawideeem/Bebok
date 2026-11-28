package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import jakarta.persistence.*;

@Entity
@Table(
        name = "group_nicknames",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_group_nickname_user",
                columnNames = {"conversation_id", "user_id"}))
public class GroupNickname {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(nullable = false, length = 60)
    private String nickname;

    protected GroupNickname() {
    }

    public GroupNickname(Conversation conversation, UserAccount user, String nickname) {
        this.conversation = conversation;
        this.user = user;
        this.nickname = nickname;
    }

    public Conversation getConversation() { return conversation; }
    public UserAccount getUser() { return user; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
}
