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

    private int position;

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

    public void setId(@NonNull String id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setAge(int age) { this.age = age; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    public void setField1(String field1) { this.field1 = field1; }
    public void setField2(String field2) { this.field2 = field2; }
    public void setField3(String field3) { this.field3 = field3; }
    public void setField4(String field4) { this.field4 = field4; }

    public int getPosition() {
        return position;
    }
    public void setPosition(int position) {
        this.position = position;
    }
}
