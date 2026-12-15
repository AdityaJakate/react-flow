package com.eqomply.rbisimplify.admin;

import jakarta.persistence.*;

@Entity
@Table(name = "app_user")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String username;
    @Column(name = "password_hash") public String passwordHash;
    public String role = "EDITOR";
}
