package com.eqomply.rbisimplify.regulator;

import jakarta.persistence.*;

@Entity
@Table(name = "regulator")
public class Regulator {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String code;
    public String name;
    public String website;
}
