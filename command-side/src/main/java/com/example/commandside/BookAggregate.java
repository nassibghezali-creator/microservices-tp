package com.example.commandside;

import com.example.coreapi.BookCreatedEvent;
import com.example.coreapi.CreateBookCommand;
import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.eventsourcing.EventSourcingHandler;
import org.axonframework.modelling.command.AggregateIdentifier;
import org.axonframework.spring.stereotype.Aggregate;

import static org.axonframework.modelling.command.AggregateLifecycle.apply;

@Aggregate
public class BookAggregate {

    @AggregateIdentifier
    private String bookId;
    private String title;

    public BookAggregate() {}

    @CommandHandler
    public BookAggregate(CreateBookCommand command) {
        apply(new BookCreatedEvent(command.getBookId(), command.getTitle()));
    }

    @EventSourcingHandler
    public void on(BookCreatedEvent event) {
        this.bookId = event.getBookId();
        this.title = event.getTitle();
    }
}
