package com.pricepulse.pricepulse_backend.infrastructure.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.*;
import java.time.Instant;

@Entity 
@Table(name = "user_containers")
public class UserContainer {
    
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn (name = "user_id",nullable = false)
    private User user;

    @Column(nullable = false,length = 100)
    private String name;

    @Column(name = "created_at",nullable = false,updatable = false)
    private Instant createdAt;

    protected UserContainer(){}

    public UserContainer(User user, String name){
        this.user = user;
        this.name = name;
    }

    @PrePersist 
    void onCreate(){
        if(this.createdAt == null){
            this.createdAt = Instant.now();
        }
    }

    public Long getId(){return id;}
    public User getUser(){ return user;}
    public void setUser(User user){this.user = user;}
    public String getName(){return name;}
    public void setName(String name){this.name = name;}
    public Instant getCreatedAt(){return createdAt;}
}
