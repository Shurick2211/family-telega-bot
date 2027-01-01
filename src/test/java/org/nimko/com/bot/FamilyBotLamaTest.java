package org.nimko.com.bot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.nimko.com.ai.AiChatService;
import org.nimko.com.ai.LocalAiChatService;
import org.nimko.com.bot.commands.CommandProcess;
import org.nimko.com.bot.messenger.IncomingMessage;
import org.nimko.com.bot.messenger.MediaFileService;
import org.nimko.com.bot.messenger.MessengerUser;
import org.nimko.com.repository.ChatContextRepository;
import org.nimko.com.services.AudioConverter;
import org.nimko.com.services.I18nService;
import org.nimko.com.services.MediaDownloadService;

class FamilyBotLamaTest {

  private final AiChatService cloud = mock(AiChatService.class);
  private final LocalAiChatService local = mock(LocalAiChatService.class);
  private final BotSenderService sender = mock(BotSenderService.class);
  private final ChatContextRepository repository = mock(ChatContextRepository.class);
  private final CommandProcess iris = mock(CommandProcess.class);
  private final I18nService i18n = mock(I18nService.class);
  private final FamilyBot bot = new FamilyBot("test_bot", cloud, local, mock(AudioConverter.class),
      mock(MediaDownloadService.class), false, i18n, sender, List.of(iris),
      mock(MediaFileService.class), repository, new ObjectMapper(), 1L) {
  };

  @Test
  void groupQuestionStaysLocalAndIsRemembered() {
    when(local.ask(anyString(), anyString())).thenReturn("ответ");
    when(i18n.getTranslate("lama.name")).thenReturn("Лама");

    bot.handleMessage(groupMessage("лама первый", null));
    verify(sender, timeout(2000)).sendReply(eq(100L), eq("🦙 Лама:\nответ"), any());
    bot.handleMessage(groupMessage("лама второй", null));

    verify(local, timeout(2000)).ask(anyString(), contains("Лама: ответ"));
    verify(repository, never()).save(any());
    verifyNoInteractions(cloud, iris);
  }

  @Test
  void replyToLamaMessageAndMentionGoToLocalModel() {
    when(local.ask(anyString(), anyString())).thenReturn("ответ");

    bot.handleMessage(groupMessage("а подробнее?", "🦙 Лама:\nПариж"));
    verify(local, timeout(2000)).ask(anyString(), contains("отвечают: Париж\nа подробнее?"));

    bot.handleMessage(groupMessage("@test_bot лама привет", null));
    verify(local, timeout(2000)).ask(anyString(), contains("привет"));

    bot.handleMessage(groupMessage("лама", "Ужин в семь"));
    verify(local, timeout(2000)).ask(anyString(), contains("Ужин в семь"));
    verifyNoInteractions(iris);
  }

  @Test
  void otherRepliesStillGoToIris() {
    bot.handleMessage(groupMessage("а подробнее?", "Париж"));
    bot.handleMessage(groupMessage("айрис, а ты?", "🦙 Париж"));

    verify(iris).isCommand("а");
    verify(iris).isCommand("айрис,");
    verifyNoInteractions(local);
  }

  private static IncomingMessage groupMessage(final String text, final String replyToBotText) {
    final IncomingMessage message = mock(IncomingMessage.class);
    final MessengerUser user = mock(MessengerUser.class);
    when(user.getPersonName()).thenReturn("Ann");
    when(message.getFrom()).thenReturn(user);
    when(message.getChatId()).thenReturn(100L);
    when(message.getMessageId()).thenReturn(5);
    when(message.isGroupChat()).thenReturn(true);
    when(message.getText()).thenReturn(text);
    if (replyToBotText != null) {
      final IncomingMessage replyTo = mock(IncomingMessage.class);
      when(replyTo.getText()).thenReturn(replyToBotText);
      when(message.getReplyToMessage()).thenReturn(replyTo);
      when(message.isReplyToBot("test_bot")).thenReturn(true);
    }
    return message;
  }
}
