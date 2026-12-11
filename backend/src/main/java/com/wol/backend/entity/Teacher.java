package com.wol.backend.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "teachers")
public class Teacher {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String lastName;
    private String firstName;
    private String middleName;
    private String department;
    private Integer maxPairsPerWeek = 10;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getMiddleName() { return middleName; }
    public void setMiddleName(String middleName) { this.middleName = middleName; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public Integer getMaxPairsPerWeek() { return maxPairsPerWeek; }
    public void setMaxPairsPerWeek(Integer maxPairsPerWeek) { this.maxPairsPerWeek = maxPairsPerWeek; }
}
