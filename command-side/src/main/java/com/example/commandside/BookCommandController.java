package com.example.commandside;

import com.example.coreapi.CreateBookCommand;
import org.axonframework.commandhandling.gateway.CommandGateway;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/books")
public class BookCommandController {

    private final CommandGateway commandGateway;

    public BookCommandController(CommandGateway commandGateway) {
        this.commandGateway = commandGateway;
    }

    @PostMapping
    public String createBook(@RequestBody CreateBookCommand command) {
        command.setBookId(UUID.randomUUID().toString());
        commandGateway.send(command);
        return "Commande envoyee pour le livre : " + command.getTitle();
    }
}
