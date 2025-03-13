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

    @Query("SELECT * FROM cards WHERE category = :category")
    List<CardItem> getCardsByCategory(String category);

    @Query("SELECT * FROM cards WHERE title = :title LIMIT 1")
    CardItem getCardByTitle(String title);

    @Insert
    void insertAll(CardItem... cards);

    @Insert
    void insertCard(CardItem cardItem);

    @Update
    void updateCard(CardItem card);

    @Query("DELETE FROM cards WHERE id = :id")
    void deleteById(int id);
}

