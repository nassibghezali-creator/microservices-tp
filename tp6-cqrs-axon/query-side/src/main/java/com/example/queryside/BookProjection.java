package com.example.queryside;

import com.example.coreapi.BookCreatedEvent;
import org.axonframework.eventhandling.EventHandler;
import org.springframework.stereotype.Component;

@Component
public class BookProjection {

    private final BookViewRepository repository;

    public BookProjection(BookViewRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    public void on(BookCreatedEvent event) {
        BookView view = new BookView();
        view.setBookId(event.getBookId());
        view.setTitle(event.getTitle());
        repository.save(view);
    }
}
