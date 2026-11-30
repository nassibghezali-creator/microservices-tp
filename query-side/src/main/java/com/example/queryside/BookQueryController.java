package com.example.queryside;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/books")
public class BookQueryController {

    private final BookViewRepository repository;

    public BookQueryController(BookViewRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<BookView> getAllBooks() {
        return repository.findAll();
    }
}
