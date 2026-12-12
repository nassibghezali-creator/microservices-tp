package com.example.queryside;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Data;

@Data
@Entity
public class BookView {
    @Id
    private String bookId;
    private String title;
}
