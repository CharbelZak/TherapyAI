package com.example.therapyai.data.local.models;

import java.util.List;
import java.util.Objects;

public class Profile {

    private String id;
    private String name;
    private String lastName;
    private String email;
    private String dateOfBirth;
    private int age;
    private String nationalId;
    private String pictureUrl;
    private List<String> dataEntryIds;

    public Profile(String id,
                   String name,
                   String lastName,
                   String email,
                   String dateOfBirth,
                   String nationalId,
                   String pictureUrl,
                   List<String> dataEntryIds) {
        this.id = id;
        this.name = name;
        this.lastName = lastName;
        this.email = email;
        this.dateOfBirth = dateOfBirth;
        this.nationalId = nationalId;
        this.pictureUrl = pictureUrl;
        this.dataEntryIds = dataEntryIds;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getDateOfBirth() { return dateOfBirth; }
    public int getAge() { return age; }
    public String getNationalId() { return nationalId; }
    public String getPictureUrl() { return pictureUrl; }
    public List<String> getDataEntryIds() { return dataEntryIds; }

    public void setId(String id) { this.id = id; }
    public void setName(String name) { this.name = name; }

    public void setLastName(String lastName) { this.lastName = lastName; }
    public void setEmail(String email) { this.email = email; }
    public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public void setAge(int age) { this.age = age; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    public void setPictureUrl(String pictureUrl) { this.pictureUrl = pictureUrl; }
    public void setDataEntryIds(List<String> dataEntryIds) { this.dataEntryIds = dataEntryIds; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Profile profile = (Profile) o;
        return age == profile.age && Objects.equals(id, profile.id) && Objects.equals(name, profile.name) && Objects.equals(nationalId, profile.nationalId) && Objects.equals(pictureUrl, profile.pictureUrl) && Objects.equals(dataEntryIds, profile.dataEntryIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, age, nationalId, pictureUrl, dataEntryIds);
    }

    public String toStringSession() {
        return  id + ", "
                + name + ", "
                + lastName + ", "
                + email + ", "
                + dateOfBirth + ", "
                ;
    }
}