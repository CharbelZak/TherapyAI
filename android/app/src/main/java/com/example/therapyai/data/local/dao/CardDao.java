package com.example.therapyai.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.therapyai.data.local.models.CardItem;

import java.util.List;

@Dao
public interface CardDao {
    @Query("SELECT * FROM cards")
    List<CardItem> getAllCards();

    @Insert
    void insertAll(CardItem... cards);

    @Update
    void update(CardItem cardItem);

    @Query("DELETE FROM cards WHERE id = :id")
    void deleteById(int id);
}

