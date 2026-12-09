package com.nearu.backend.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.messaging.MessagingRepository.ConversationRow;
import com.nearu.backend.messaging.MessagingRepository.MessageRow;
import com.nearu.backend.messaging.MessagingRepository.Participants;

@ExtendWith(MockitoExtension.class)
class MessagingServiceTest {

    private static final UUID REQUEST = UUID.randomUUID();
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID PROFESSIONAL = UUID.randomUUID();
    private static final UUID STRANGER = UUID.randomUUID();
    private static final UUID CONVERSATION = UUID.randomUUID();
    private static final Participants PARTICIPANTS = new Participants(CUSTOMER, PROFESSIONAL, "Fuite sous l'évier",
            "Yasmine Mars", "Ali Plomberie");

    @Mock
    private MessagingRepository repository;

    @InjectMocks
    private MessagingService service;

    @Test
    void customerSendsAMessageAndSeesItOnTheRightSide() {
        when(repository.findParticipants(REQUEST)).thenReturn(Optional.of(PARTICIPANTS));
        when(repository.conversationFor(REQUEST, PARTICIPANTS)).thenReturn(CONVERSATION);
        when(repository.findMessages(REQUEST)).thenReturn(List.of(
                new MessageRow(UUID.randomUUID(), CUSTOMER, "Bonjour, êtes-vous libre jeudi ?", Instant.now())));

        var thread = service.send(CUSTOMER, REQUEST, "  Bonjour, êtes-vous libre jeudi ?  ");

        verify(repository).insertMessage(CONVERSATION, CUSTOMER, "Bonjour, êtes-vous libre jeudi ?");
        assertThat(thread.otherName()).isEqualTo("Ali Plomberie");
        assertThat(thread.messages()).singleElement().satisfies(m -> {
            assertThat(m.mine()).isTrue();
            assertThat(m.senderName()).isEqualTo("Yasmine M.");
        });
    }

    @Test
    void providerReadsTheHistoryAndMessagesAreMarkedRead() {
        when(repository.findParticipants(REQUEST)).thenReturn(Optional.of(PARTICIPANTS));
        when(repository.findMessages(REQUEST)).thenReturn(List.of(
                new MessageRow(UUID.randomUUID(), CUSTOMER, "Bonjour", Instant.now()),
                new MessageRow(UUID.randomUUID(), PROFESSIONAL, "Oui, jeudi 10 h.", Instant.now())));

        var thread = service.thread(PROFESSIONAL, REQUEST);

        verify(repository).markRead(REQUEST, PROFESSIONAL);
        assertThat(thread.otherName()).isEqualTo("Yasmine M.");
        assertThat(thread.messages()).extracting(MessagingService.MessageView::mine).containsExactly(false, true);
    }

    @Test
    void someoneOutsideTheRequestGetsNotFound() {
        when(repository.findParticipants(REQUEST)).thenReturn(Optional.of(PARTICIPANTS));

        assertError(() -> service.thread(STRANGER, REQUEST), HttpStatus.NOT_FOUND);
        assertError(() -> service.send(STRANGER, REQUEST, "Bonjour"), HttpStatus.NOT_FOUND);
        verify(repository, never()).insertMessage(any(), any(), anyString());
        verify(repository, never()).markRead(any(), any());
    }

    @Test
    void unknownRequestGivesNotFound() {
        when(repository.findParticipants(REQUEST)).thenReturn(Optional.empty());

        assertError(() -> service.thread(CUSTOMER, REQUEST), HttpStatus.NOT_FOUND);
    }

    @Test
    void emptyOrTooLongMessageIsRefused() {
        assertError(() -> service.send(CUSTOMER, REQUEST, "   "), HttpStatus.BAD_REQUEST);
        assertError(() -> service.send(CUSTOMER, REQUEST, null), HttpStatus.BAD_REQUEST);
        assertError(() -> service.send(CUSTOMER, REQUEST, "x".repeat(2001)), HttpStatus.BAD_REQUEST);
        verify(repository, never()).insertMessage(any(), any(), anyString());
    }

    @Test
    void conversationListShowsTheOtherPersonForEachSide() {
        ConversationRow row = new ConversationRow(REQUEST, "Fuite", CUSTOMER, "Yasmine Mars", "Ali Plomberie",
                "Merci !", Instant.now(), 2);
        when(repository.findConversations(CUSTOMER)).thenReturn(List.of(row));
        when(repository.findConversations(PROFESSIONAL)).thenReturn(List.of(row));

        assertThat(service.conversations(CUSTOMER).get(0).otherName()).isEqualTo("Ali Plomberie");
        assertThat(service.conversations(PROFESSIONAL).get(0).otherName()).isEqualTo("Yasmine M.");
        assertThat(service.conversations(CUSTOMER).get(0).unread()).isEqualTo(2);
    }

    private static void assertError(Runnable call, HttpStatus expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.getStatus()).isEqualTo(expected));
    }
}
