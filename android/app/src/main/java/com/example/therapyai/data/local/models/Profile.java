package com.example.therapyai.data.local.models;

import java.util.List;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.annotation.NonNull;
@Entity(tableName = "profiles")
public class Profile {
    @PrimaryKey
    @NonNull
    private String id;      // email? ID?
    private String name;
    private int age;
    private String nationalId;
    private String field1;
    private String field2;
    private String field3;
    private String field4;

    // Constructors, getters, and setters
    public Profile(@NonNull String id, String name, int age, String nationalId,
                   String f1, String f2, String f3, String f4) {
        this.id = id;
        this.name = name;
        this.age = age;
        this.nationalId = nationalId;
        this.field1 = f1;
        this.field2 = f2;
        this.field3 = f3;
        this.field4 = f4;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public int getAge() { return age; }
    public String getNationalId() { return nationalId; }
    public String getField1() { return field1; }
    public String getField2() { return field2; }
    public String getField3() { return field3; }
    public String getField4() { return field4; }
}
