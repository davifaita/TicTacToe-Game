package jogodavelha;

import java.util.concurrent.atomic.AtomicBoolean;

public class Partida implements Runnable {

    private final JogadorHandler jogador1;
    private final JogadorHandler jogador2;
    private JogadorHandler jogadorAtual;
    private final ServidorJogo servidor;

    // O tabuleiro é o estado compartilhado. O acesso a ele deve ser sincronizado.
    private final char[][] tabuleiro;

    // Atômicos para garantir a segurança em ambiente concorrente para as decisões pós-jogo
    private final AtomicBoolean jogador1QuerRevanche = new AtomicBoolean(false);
    private final AtomicBoolean jogador2QuerRevanche = new AtomicBoolean(false);
    private final AtomicBoolean jogador1Decidiu = new AtomicBoolean(false);
    private final AtomicBoolean jogador2Decidiu = new AtomicBoolean(false);

    public Partida(JogadorHandler jogador1, JogadorHandler jogador2, ServidorJogo servidor) {
        this.jogador1 = jogador1;
        this.jogador2 = jogador2;
        this.tabuleiro = new char[3][3];
        // Associa esta partida aos handlers dos jogadores
        this.jogador1.setPartida(this);
        this.jogador2.setPartida(this);
        this.servidor = servidor;
    }

    @Override
    public void run() {
        try {
            inicializarTabuleiro();

            // Define o estado dos jogadores para JOGANDO
            jogador1.setEstado(JogadorHandler.EstadoJogador.JOGANDO);
            jogador2.setEstado(JogadorHandler.EstadoJogador.JOGANDO);

            // Informa os jogadores que a partida começou
            jogador1.sendMessage("Partida encontrada! Você é 'X'. Seu oponente é " + jogador2.getNomeJogador());
            jogador2.sendMessage("Partida encontrada! Você é 'O'. Seu oponente é " + jogador1.getNomeJogador());

            // Sorteia quem começa
            jogadorAtual = (Math.random() < 0.5) ? jogador1 : jogador2;

            // Loop principal do jogo
            while (true) {
                jogadorAtual.sendMessage("--- SUA VEZ ---");
                getOponente(jogadorAtual).sendMessage("Aguarde a vez de " + jogadorAtual.getNomeJogador());

                enviarEstadoTabuleiro();

                
                synchronized (this) {
                    wait();
                }

                if (verificarVitoria()) {
                    enviarEstadoTabuleiro();
                    jogadorAtual.sendMessage("!!! VOCÊ VENCEU !!!");
                    getOponente(jogadorAtual).sendMessage("!!! VOCÊ PERDEU !!!");
                    System.out.println("Fim de jogo. Vencedor: " + jogadorAtual.getNomeJogador());
                    break;
                }

                if (verificarEmpate()) {
                    enviarEstadoTabuleiro();
                    jogador1.sendMessage("!!! EMPATE !!!");
                    jogador2.sendMessage("!!! EMPATE !!!");
                    System.out.println("Fim de jogo. Empate.");
                    break;
                }

                // Troca o jogador
                jogadorAtual = getOponente(jogadorAtual);
            }

            // Fase pós-jogo
            gerenciarFimDeJogo();

        } catch (InterruptedException e) {
            System.err.println("Partida interrompida: " + e.getMessage());
            Thread.currentThread().interrupt();
        } finally {
            // Garante que as referências sejam limpas ao final da thread da partida
            limparReferencias();
        }
    }

    private void inicializarTabuleiro() {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                tabuleiro[i][j] = ' ';
            }
        }
    }

    private synchronized void enviarEstadoTabuleiro() {
        String estado = "\nTABULEIRO ATUAL:\n";
        for (int i = 0; i < 3; i++) {
            estado += " " + tabuleiro[i][0] + " | " + tabuleiro[i][1] + " | " + tabuleiro[i][2] + " \n";
            if (i < 2) {
                estado += "---|---|---\n";
            }
        }
        estado += "\nPara jogar, envie as coordenadas (ex: 1,1)";
        jogador1.sendMessage(estado);
        jogador2.sendMessage(estado);
    }

    public synchronized void processarJogada(JogadorHandler jogador, String jogada) {
        if (jogador != jogadorAtual) {
            jogador.sendMessage("Não é a sua vez.");
            return;
        }

        try {
            String[] parts = jogada.split(",");
            int linha = Integer.parseInt(parts[0].trim()) - 1;
            int coluna = Integer.parseInt(parts[1].trim()) - 1;

            if (linha >= 0 && linha < 3 && coluna >= 0 && coluna < 3 && tabuleiro[linha][coluna] == ' ') {
                tabuleiro[linha][coluna] = (jogador == jogador1) ? 'X' : 'O';
                notify(); // Acorda a thread da partida para continuar o jogo
            } else {
                jogador.sendMessage("Jogada inválida. Tente novamente.");
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            jogador.sendMessage("Formato de jogada inválido. Use: linha,coluna (ex: 1,1)");
        }
    }

    private void gerenciarFimDeJogo() throws InterruptedException {
        // Define o estado dos jogadores para AGUARDANDO_DECISAO
        jogador1.setEstado(JogadorHandler.EstadoJogador.AGUARDANDO_DECISAO);
        jogador2.setEstado(JogadorHandler.EstadoJogador.AGUARDANDO_DECISAO);

        String menu = "\nFim de jogo! Escolha uma opção:\n" +
                      "1 - Revanche\n" +
                      "2 - Voltar para a lista de espera\n" +
                      "3 - Sair";
        jogador1.sendMessage(menu);
        jogador2.sendMessage(menu);

        // Aguarda a decisão de ambos os jogadores
        synchronized (this) {
            while (!jogador1Decidiu.get() || !jogador2Decidiu.get()) {
                wait(30000); // Espera com timeout para evitar bloqueio eterno
                if (!jogador1Decidiu.get() && jogador1.isConectado()) {
                     // Se o jogador 1 não decidiu, mas ainda está conectado, podemos considerá-lo como se quisesse voltar para a fila
                }
                 if (!jogador2Decidiu.get() && jogador2.isConectado()) {
                     // Idem para o jogador 2
                }
                 // Se um jogador desconectou, o JogadorHandler cuidará disso. A partida pode prosseguir.
                 if(!jogador1.isConectado()) jogador1Decidiu.set(true);
                 if(!jogador2.isConectado()) jogador2Decidiu.set(true);
            }
        }

        if (jogador1QuerRevanche.get() && jogador2QuerRevanche.get()) {
            System.out.println("Iniciando revanche entre " + jogador1.getNomeJogador() + " e " + jogador2.getNomeJogador());
            servidor.iniciarNovaPartida(new Partida(jogador1, jogador2, servidor));
        } else {
            // Se a revanche não foi aceita por ambos, trata as decisões individuais
            if (jogador1QuerRevanche.get() && !jogador2QuerRevanche.get() && jogador2.isConectado()) {
                jogador1.sendMessage(jogador2.getNomeJogador() + " não aceitou a revanche. Você voltará para a fila de espera.");
                servidor.adicionarJogadorAEspera(jogador1);
            }
            if (jogador2QuerRevanche.get() && !jogador1QuerRevanche.get() && jogador1.isConectado()) {
                jogador2.sendMessage(jogador1.getNomeJogador() + " não aceitou a revanche. Você voltará para a fila de espera.");
                servidor.adicionarJogadorAEspera(jogador2);
            }
        }
    }

    public synchronized void processarDecisaoPosJogo(JogadorHandler jogador, String decisao) {
        AtomicBoolean decidiu = (jogador == jogador1) ? jogador1Decidiu : jogador2Decidiu;
        if (decidiu.get()) return; // Já decidiu

        switch (decisao) {
            case "1": // Revanche
                if (jogador == jogador1) jogador1QuerRevanche.set(true);
                else jogador2QuerRevanche.set(true);
                getOponente(jogador).sendMessage(jogador.getNomeJogador() + " quer uma revanche!");
                jogador.sendMessage("Você pediu revanche. Aguardando oponente...");
                break;
            case "2": // Voltar para a lista de espera
                servidor.adicionarJogadorAEspera(jogador);
                jogador.sendMessage("Você voltou para a fila. Aguardando um novo oponente...");
                break;
            case "3": // Sair
                jogador.encerrarConexao();
                break;
            default:
                jogador.sendMessage("Opção inválida.");
                return; // Não conta como uma decisão válida
        }
        decidiu.set(true);
        notifyAll(); // Notifica a thread da partida que uma decisão foi tomada
    }

    private void limparReferencias() {
        // Desvincula a partida dos jogadores para evitar vazamentos de memória e interações indevidas.
        // Se a partida atual do jogador for esta, desvincula.
        if (this.jogador1 != null && this.jogador1.getPartida() == this) {
            this.jogador1.setPartida(null);
        }
        if (this.jogador2 != null && this.jogador2.getPartida() == this) {
            this.jogador2.setPartida(null);
        }
    }

    private synchronized boolean verificarVitoria() {
        char simbolo = (jogadorAtual == jogador1) ? 'X' : 'O';
        // Verificar linhas e colunas
        for (int i = 0; i < 3; i++) {
            if ((tabuleiro[i][0] == simbolo && tabuleiro[i][1] == simbolo && tabuleiro[i][2] == simbolo) ||
                (tabuleiro[0][i] == simbolo && tabuleiro[1][i] == simbolo && tabuleiro[2][i] == simbolo)) {
                return true;
            }
        }
        // Verificar diagonais
        return (tabuleiro[0][0] == simbolo && tabuleiro[1][1] == simbolo && tabuleiro[2][2] == simbolo) ||
               (tabuleiro[0][2] == simbolo && tabuleiro[1][1] == simbolo && tabuleiro[2][0] == simbolo);
    }

    private synchronized boolean verificarEmpate() {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (tabuleiro[i][j] == ' ') {
                    return false; // Ainda há espaço vazio
                }
            }
        }
        return true; // Tabuleiro cheio
    }

    public synchronized void notificarDesistencia(JogadorHandler desistente) {
        JogadorHandler vencedor = getOponente(desistente);
        // Apenas notifica o oponente se ele ainda estiver nesta partida.
        // Se o oponente já estiver em outra partida (partida != this), não faz nada.
        if (vencedor != null && vencedor.isConectado() && vencedor.getPartida() == this) {
            vencedor.sendMessage(desistente.getNomeJogador() + " desconectou.");
            vencedor.sendMessage("Você voltará para a fila de espera.");
            servidor.adicionarJogadorAEspera(vencedor);
        }
        System.out.println("Jogador " + desistente.getNomeJogador() + " desistiu.");
        // Marca ambos como 'decidido' para que a partida possa terminar
        jogador1Decidiu.set(true);
        jogador2Decidiu.set(true);
        notifyAll(); // Finaliza a partida
    }

    private JogadorHandler getOponente(JogadorHandler jogador) {
        return (jogador == jogador1) ? jogador2 : jogador1;
    }
}