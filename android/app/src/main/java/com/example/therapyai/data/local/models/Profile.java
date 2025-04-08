package com.example.therapyai.data.local.models;

import java.util.List;
import java.util.Objects;

public class Profile {

    private String id;
    private String name;
    private int age;
    private String nationalId;
    private String pictureUrl;
    private List<String> dataEntryIds;

    public Profile(String id, String name, int age, String nationalId, String pictureUrl, List<String> dataEntryIds) {
        this.id = id;
        this.name = name;
        this.age = age;
        this.nationalId = nationalId;
        this.pictureUrl = pictureUrl;
        this.dataEntryIds = dataEntryIds;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public int getAge() { return age; }
    public String getNationalId() { return nationalId; }
    public String getPictureUrl() { return pictureUrl; }
    public List<String> getDataEntryIds() { return dataEntryIds; }

    public void setId(String id) { this.id = id; }
    public void setName(String name) { this.name = name; }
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

    @Override
    public String toString() {
        return "Profile{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", age=" + age +
                '}';
    }
}