package jogodavelha;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ServidorJogo {

    private static final int PORT = 12345;
    // Lista para jogadores esperando um oponente. Sincronizada para acesso concorrente.
    private final CopyOnWriteArrayList<JogadorHandler> jogadoresEmEspera = new CopyOnWriteArrayList<>();
    // Usando um ExecutorService para gerenciar o pool de threads de forma mais eficiente.
    private final ExecutorService poolDeThreads = Executors.newCachedThreadPool();

    public static void main(String[] args) {
        new ServidorJogo().iniciar();
    }

    public void iniciar() {
        System.out.println("Servidor do Jogo da Velha iniciado na porta " + PORT);
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {

            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("Novo jogador conectado: " + clientSocket.getInetAddress().getHostAddress());
                JogadorHandler jogadorHandler = new JogadorHandler(clientSocket, this);
                poolDeThreads.execute(jogadorHandler); // Usa o pool para executar o handler do jogador.
            }

        } catch (IOException e) {
            System.err.println("Erro no servidor: " + e.getMessage());
        }
    }

    public synchronized void adicionarJogadorAEspera(JogadorHandler jogador) {
        // Evita adicionar o mesmo jogador mais de uma vez
        if (jogadoresEmEspera.contains(jogador)) {
            return;
        }
        jogador.setEstado(JogadorHandler.EstadoJogador.NA_FILA);
        jogadoresEmEspera.add(jogador);
        System.out.println(jogador.getNomeJogador() + " entrou na fila de espera.");
        if (jogadoresEmEspera.size() >= 2) {
            JogadorHandler jogador1 = jogadoresEmEspera.remove(0);
            JogadorHandler jogador2 = jogadoresEmEspera.remove(0);
            System.out.println("Pareando " + jogador1.getNomeJogador() + " e " + jogador2.getNomeJogador());
            iniciarNovaPartida(new Partida(jogador1, jogador2, this));
        }
    }

    public void iniciarNovaPartida(Partida partida) {
        poolDeThreads.execute(partida);
    }
}