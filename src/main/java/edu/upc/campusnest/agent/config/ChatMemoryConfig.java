package edu.upc.campusnest.agent.config;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Memoria de los agentes con una ventana corta. Por defecto Spring AI reenvia hasta 20 mensajes en CADA
 * llamada al modelo, y con el plan gratuito de Groq (8.000 tokens por minuto) eso agota el cupo muy rapido.
 * Con 6 mensajes (3 intercambios) el agente sigue entendiendo "ahora solo con bano propio" o "si, esa".
 * Este bean reemplaza al que Spring AI crea por defecto; el repositorio JDBC sigue siendo el mismo.
 */
@Configuration
public class ChatMemoryConfig {

    private static final int MAX_MESSAGES = 6;

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository repository) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)
                .maxMessages(MAX_MESSAGES)
                .build();
    }
}
