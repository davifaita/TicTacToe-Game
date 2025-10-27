package jogodavelha;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.UnknownHostException;

public class ClienteJogo {

    public static void main(String[] args) {
        String hostname = "localhost";
        int port = 12345;

        try (Socket socket = new Socket(hostname, port)) {
            System.out.println("Conectado ao servidor do Jogo da Velha.");

            // Thread para receber mensagens do servidor
            new Thread(() -> {
                try {
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                    String serverResponse;
                    // O loop termina quando a conexão é fechada (readLine retorna null)
                    while ((serverResponse = in.readLine()) != null) {
                        System.out.println(serverResponse);
                       
                        if ("FIM_DE_JOGO".equals(serverResponse)) {
                            System.out.println("Você foi desconectado pelo servidor.");
                            System.exit(0); // Encerra a aplicação cliente
                        }
                    }
                } catch (IOException e) { // Ocorre quando o socket é fechado
                    System.out.println("\nConexão com o servidor perdida.");
                }
            }).start();

            // Thread principal para enviar mensagens para o servidor
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader consoleReader = new BufferedReader(new InputStreamReader(System.in));
            
            String userInput;
            while ((userInput = consoleReader.readLine()) != null) {
                out.println(userInput); // Envia o nome, as jogadas, ou o comando "jogar novamente"
                if ("sair".equalsIgnoreCase(userInput)) { 
                    break;
                }
            }

        } catch (UnknownHostException ex) {
            System.err.println("Servidor não encontrado: " + ex.getMessage());
        } catch (IOException ex) {
            System.err.println("Erro de I/O ao conectar com o servidor: " + ex.getMessage());
        } finally {
            System.out.println("Desconectado.");
        }
    }
}