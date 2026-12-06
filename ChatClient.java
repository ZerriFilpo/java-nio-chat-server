import java.io.*;
import java.net.*;
import java.nio.charset.Charset;
import java.util.*;
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;


public class ChatClient {

    // Variáveis relacionadas com a interface gráfica --- * NÃO MODIFICAR *
    JFrame frame = new JFrame("Chat Client");
    private JTextField chatBox = new JTextField();
    private JTextArea chatArea = new JTextArea();
    // --- Fim das variáveis relacionadas coma interface gráfica

    // Se for necessário adicionar variáveis ao objecto ChatClient, devem
    // ser colocadas aqui

    Socket userSocket;

    
    // Método a usar para acrescentar uma string à caixa de texto
    // * NÃO MODIFICAR *
    public void printMessage(final String message) {
        chatArea.append(message);
    }

    
    // Construtor
    public ChatClient(String server, int port) throws IOException {

        // Inicialização da interface gráfica --- * NÃO MODIFICAR *
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel panel = new JPanel();
        panel.setLayout(new BorderLayout());
        panel.add(chatBox);
        frame.setLayout(new BorderLayout());
        frame.add(panel, BorderLayout.SOUTH);
        frame.add(new JScrollPane(chatArea), BorderLayout.CENTER);
        frame.setSize(500, 300);
        frame.setVisible(true);
        chatArea.setEditable(false);
        chatBox.setEditable(true);
        chatBox.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                try {
                    newMessage(chatBox.getText());
                } catch (IOException ex) {
                } finally {
                    chatBox.setText("");
                }
            }
        });
        frame.addWindowListener(new WindowAdapter() {
            public void windowOpened(WindowEvent e) {
                chatBox.requestFocusInWindow();
            }
        });
        // --- Fim da inicialização da interface gráfica

        // Se for necessário adicionar código de inicialização ao
        // construtor, deve ser colocado aqui

        userSocket = new Socket(server, port);



    }


    // Método invocado sempre que o utilizador insere uma mensagem
    // na caixa de entrada
    public void newMessage(String message) throws IOException {
        // PREENCHER AQUI com código que envia a mensagem ao servidor

        String res = message;

        if (!message.isEmpty() && message.charAt(0) == '/'){

            String[] pedacos = message.split(" ");

            if(!pedacos[0].equals("/leave") && !pedacos[0].equals("/join") && !pedacos[0].equals("/nick") && !pedacos[0].equals("/bye") && 
            !pedacos[0].equals("/priv")){

                res = "/" + message;

            }

        }

        OutputStream out = userSocket.getOutputStream();

        byte[] out_byte = (res + "\n").getBytes(Charset.forName("UTF8"));

        out.write(out_byte);

    }

    
    // Método principal do objecto
    public void run() throws IOException {
        // PREENCHER AQUI

        InputStreamReader in = new InputStreamReader(userSocket.getInputStream(), "UTF-8");

        BufferedReader bufferedReader = new BufferedReader(in);

        while(true){

            String mensgaem = bufferedReader.readLine();

            if(mensgaem == null) return;

            SwingUtilities.invokeLater(() -> printMessage(formatar(mensgaem) + "\n"));

            if ("BYE".equals(mensgaem)){

                userSocket.close();

                SwingUtilities.invokeLater(() -> frame.dispose());

                return;

            }

        }


    }

    public String formatar(String linha){

        String[] pedacos = linha.split(" ", 3);

        if (pedacos.length == 2){

            if("JOINED".equals(pedacos[0])){

                String res = pedacos[1] + " " + "entrou na sala";

                return res;

            }

            if("LEFT".equals(pedacos[0])){

                String res = pedacos[1] + " " + "saiu da sala";

                return res;

            }

        }

        if (pedacos.length == 3){

            if ("PRIVATE".equals(pedacos[0])){

                String res = "mensagem privada de " + pedacos[1] + ": " + pedacos[2];

                return res;

            }

            if("MESSAGE".equals(pedacos[0])){

                String res = pedacos[1] + ": " + pedacos[2];

                return res;

            }

            if("NEWNICK".equals(pedacos[0])){

                String res = pedacos[1] + " mudou de nome para " + pedacos[2];

                return res;

            }

        }

        return linha;

    }
    

    // Instancia o ChatClient e arranca-o invocando o seu método run()
    // * NÃO MODIFICAR *
    public static void main(String[] args) throws IOException {
        ChatClient client = new ChatClient(args[0], Integer.parseInt(args[1]));
        client.run();
    }

}
