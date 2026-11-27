package com.socialapp.chat;

import com.socialapp.user.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.time.Instant;

@Entity
@Table(name = "conversations")
public class Conversation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "first_user_id", nullable = false)
    private UserAccount firstUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "second_user_id", nullable = false)
    private UserAccount secondUser;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "group_chat", nullable = false, columnDefinition = "boolean not null default false")
    private boolean group;

    @Column(name = "group_name", length = 60)
    private String name;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "conversation_participants",
            joinColumns = @JoinColumn(name = "conversation_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<UserAccount> participants = new LinkedHashSet<>();

    protected Conversation() {
    }

    public Conversation(UserAccount firstUser, UserAccount secondUser) {
        this.firstUser = firstUser;
        this.secondUser = secondUser;
    }

    public Conversation(UserAccount creator, Set<UserAccount> participants, String name) {
        this.firstUser = creator;
        this.secondUser = creator;
        this.group = true;
        this.participants.addAll(participants);
        this.name = name;
    }

    public Long getId() { return id; }
    public UserAccount getFirstUser() { return firstUser; }
    public UserAccount getSecondUser() { return secondUser; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isGroup() { return group; }
    public String getName() { return name; }
    public List<UserAccount> getParticipants() {
        return group ? List.copyOf(participants) : List.of(firstUser, secondUser);
    }
    public boolean includes(UserAccount user) {
        if (group) {
            return participants.stream().anyMatch(participant -> participant.getId().equals(user.getId()));
        }
        return firstUser.getId().equals(user.getId()) || secondUser.getId().equals(user.getId());
    }
    public void removeParticipant(UserAccount user) {
        participants.removeIf(participant -> participant.getId().equals(user.getId()));
    }
    public void replaceUserReferences(UserAccount deletedUser, UserAccount replacement) {
        if (firstUser.getId().equals(deletedUser.getId())) {
            firstUser = replacement;
        }
        if (secondUser.getId().equals(deletedUser.getId())) {
            secondUser = replacement;
        }
    }
    public UserAccount otherUser(UserAccount user) {
        if (group) {
            throw new IllegalStateException("Rozmowa grupowa nie ma jednego rozmówcy");
        }
        return firstUser.getId().equals(user.getId()) ? secondUser : firstUser;
    }
}
