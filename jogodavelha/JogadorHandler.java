package jogodavelha;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketException;

public class JogadorHandler implements Runnable {
    private final Socket clientSocket;
    private final ServidorJogo servidor;
    private PrintWriter out;
    private BufferedReader in;
    private String nomeJogador;
    private Partida partidaAtual;
    private EstadoJogador estado;
    private volatile boolean conectado;

    public enum EstadoJogador {
        AGUARDANDO_NOME,
        NA_FILA,
        JOGANDO,
        AGUARDANDO_DECISAO
    }

    public JogadorHandler(Socket socket, ServidorJogo servidor) {
        this.clientSocket = socket;
        this.servidor = servidor;
    }

    @Override
    public void run() {
        try {
            conectado = true;
            out = new PrintWriter(clientSocket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));

            estado = EstadoJogador.AGUARDANDO_NOME;
            out.println("Bem-vindo ao Jogo da Velha! Por favor, digite seu nome:");
            nomeJogador = in.readLine();
            if (nomeJogador == null || nomeJogador.trim().isEmpty()) {
                nomeJogador = "Jogador Anônimo";
            }
            out.println("Olá, " + nomeJogador + "! Aguardando um oponente...");
            servidor.adicionarJogadorAEspera(this);

            // Loop de vida do jogador no servidor
            String inputLine;
            while (conectado && (inputLine = in.readLine()) != null) {
                if ("sair".equalsIgnoreCase(inputLine)) {
                    break;
                }
                
                switch (estado) {
                    case JOGANDO:
                        if (partidaAtual != null) {
                            partidaAtual.processarJogada(this, inputLine);
                        }
                        break;
                    case AGUARDANDO_DECISAO:
                        if (partidaAtual != null) {
                            partidaAtual.processarDecisaoPosJogo(this, inputLine);
                        }
                        break;
                    default:
                        // Ignora input enquanto está na fila ou aguardando nome (já foi tratado)
                        sendMessage("Aguarde... Nenhuma ação necessária no momento.");
                        break;
                }
            }
        } catch (SocketException e) {
            System.out.println("Jogador " + (nomeJogador != null ? nomeJogador : "") + " desconectou-se abruptamente.");
        } catch (IOException e) {
            System.err.println("Erro no handler do jogador " + nomeJogador + ": " + e.getMessage());
        } finally {
            conectado = false;
            if (partidaAtual != null) {
                partidaAtual.notificarDesistencia(this);
            }
            try {
                clientSocket.close();
            } catch (IOException e) {
                System.err.println("Erro ao fechar socket do jogador: " + e.getMessage());
            }
            System.out.println("Conexão com " + (nomeJogador != null ? nomeJogador : "jogador") + " encerrada.");
        }
    }

    public void sendMessage(String message) {
        out.println(message);
    }

    public String getNomeJogador() {
        return nomeJogador;
    }

    public Partida getPartida() {
        return partidaAtual;
    }

    public void setPartida(Partida partida) {
        this.partidaAtual = partida;
    }

    public void setEstado(EstadoJogador estado) {
        this.estado = estado;
    }

    public void encerrarConexao() {
        try {
            conectado = false;
            sendMessage("FIM_DE_JOGO"); // Sinaliza ao cliente para fechar
            clientSocket.close(); // Força o fechamento do socket
        } catch (IOException e) {
            // Ignora, pois estamos encerrando a conexão de qualquer maneira
        }
    }

    public boolean isConectado() {
        return conectado && !clientSocket.isClosed();
    }
}