import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.*;
import java.util.*;



public class ChatServer{

  enum State {
    
    REG,
    WAITING,
    ONLINE    
    
  }

  static class User{

    public String nick;
    public State state;
    public String sala;
    public ByteBuffer buffer;

    User(){

      this.state = State.REG;
      this.buffer = ByteBuffer.allocate(16384);

    }
    
  }   


  // Decoder for incoming text -- assume UTF-8
  static private final Charset charset = Charset.forName("UTF8");
  static Selector selector;
  static Set<String> nicks_usados = new HashSet<>();



  static public void main( String args[] ) throws Exception {
    // Parse port from command line
    int port = Integer.parseInt( args[0] );
    
    try {
      // Instead of creating a ServerSocket, create a ServerSocketChannel
      ServerSocketChannel ssc = ServerSocketChannel.open();

      // Set it to non-blocking, so we can use select
      ssc.configureBlocking( false );

      // Get the Socket connected to this channel, and bind it to the
      // listening port
      ServerSocket ss = ssc.socket();
      InetSocketAddress isa = new InetSocketAddress( port );
      ss.bind( isa );

      // Create a new Selector for selecting
      selector = Selector.open();

      // Register the ServerSocketChannel, so we can listen for incoming
      // connections
      ssc.register( selector, SelectionKey.OP_ACCEPT );
      System.out.println( "Listening on port "+port );

      while (true) {
        // See if we've had any activity -- either an incoming connection,
        // or incoming data on an existing connection
        int num = selector.select();

        // If we don't have any activity, loop around and wait again
        if (num == 0) {
          continue;
        }

        // Get the keys corresponding to the activity that has been
        // detected, and process them one by one
        Set<SelectionKey> keys = selector.selectedKeys();
        Iterator<SelectionKey> it = keys.iterator();
        while (it.hasNext()) {
          // Get a key representing one of bits of I/O activity
          SelectionKey key = it.next();

          // What kind of activity is it?
          if (key.isAcceptable()) {

            // It's an incoming connection.  Register this socket with
            // the Selector so we can listen for input on it
            Socket s = ss.accept();
            System.out.println( "Got connection from "+s );

            // Make sure to make it non-blocking, so we can use a selector
            // on it.
            SocketChannel sc = s.getChannel();
            sc.configureBlocking( false );

            // Register it with the selector, for reading
            sc.register( selector, SelectionKey.OP_READ, new User());

          } else if (key.isReadable()) {

            SocketChannel sc = null;

            try {

              // It's incoming data on a connection -- process it
              sc = (SocketChannel)key.channel();
              boolean ok = processInput( sc );

              // If the connection is dead, remove it from the selector
              // and close it
              if (!ok) {
                sair(key, sc);
              }

            } catch( IOException ie ) {

              // On exception, remove this channel from the selector
              sair(key, sc);
              System.out.println( "Closed "+sc );
            }
          }
        }

        // We remove the selected keys, because we've dealt with them.
        keys.clear();
      }
    } catch( IOException ie ) {
      System.err.println( ie );
    }
  }


  // Just read the message from the socket and send it to stdout
  static private boolean processInput( SocketChannel sc ) throws IOException {
    
    SelectionKey atual = sc.keyFor(selector);

    User u = ((User) atual.attachment());

    ByteBuffer userbuffer = u.buffer;

    int fechado = sc.read( userbuffer );
    userbuffer.flip();

    // If no data, close the connection
    if (fechado==-1) return false;

    int i = userbuffer.position();

    while (userbuffer.position() < userbuffer.limit()) {

      boolean achou = false;

      for (int j = userbuffer.position(); j < userbuffer.limit(); j++){

        if (userbuffer.get(j) == '\n'){

          i = j;

          achou = true;

          break;

        }        

      }

      if (achou){

          byte[] linha = new byte[i-userbuffer.position()];

          userbuffer.get(linha);
        
          String linha_str = new String(linha, charset);

          if (e_comando(linha_str)){

            String[] pedacos = linha_str.split(" ");

            String resposta = comandos(atual, pedacos);

            enviar(sc, resposta);

            if (resposta.equals("BYE")){

              return false;

            }

          }else{

            if (!linha_str.isEmpty() && linha_str.charAt(0) == '/')

              linha_str = linha_str.substring(1);

            if (u.state.equals(State.REG) || u.state.equals(State.WAITING)){

              enviar(sc, "ERROR");

            }

            else enviar_mensagem(u.sala, linha_str, atual, 0);

          }

          userbuffer.get();

        } 

        else{

          break;

        }
      
    }

    userbuffer.compact();

    if (!userbuffer.hasRemaining()) return false;

    /* /nick 
    
    if (((User) atual.attachment()).nick == null){

      String message = decoder.decode(userbuffer).toString();
      userbuffer.compact();
      System.out.print("New username:"+ " " + message );

      String nickname = message.trim();

      ((User) atual.attachment()).nick = nickname;

      return true;

    }*/

    // Decode and print the message to stdout
    /*Iterator<SelectionKey> it = users.iterator();
     
    while (it.hasNext()) {
      
      SelectionKey user = it.next();

      if (user.channel() instanceof ServerSocketChannel){

        continue;

      }

      //if (user.equals(sc.keyFor(selector))) continue;

      SocketChannel answer;

      answer = (SocketChannel)user.channel();

      buffer.clear();

      String nick = ((User) atual.attachment()).nick;

      String send = nick + ": " +  message;

      buffer.put(send.getBytes(charset));

      buffer.flip();

      answer.write(buffer);

    } */

    return true;

  }


  static public String comandos(SelectionKey user, String[] pedacos)throws IOException{

    String comando = pedacos[0];

    User u = (User) user.attachment();

    if (comando.equals("/priv")){

      if (u.state.equals(State.REG)) return "ERROR";

      String junta = String.join(" ", pedacos);

      if (pedacos.length < 3) return "ERROR";

      if (!nicks_usados.contains(pedacos[1])) return "ERROR";

      enviar_mensagem(u.sala, junta, user, 2);

      return "OK";

    }

    if (comando.equals("/nick")){

      if (pedacos.length != 2) return "ERROR"; 

      if (nicks_usados.contains(pedacos[1])) return "ERROR";

      if (u.state.equals(State.REG)) 
        
        u.state = State.WAITING;

      else{
        
        nicks_usados.remove(u.nick);

        String old_nick = u.nick;

        u.nick = pedacos[1];

        nicks_usados.add(pedacos[1]);

        if (u.state == State.ONLINE){

          String new_nick = "NEWNICK " + old_nick;

          enviar_mensagem(u.sala, new_nick, user, 1);

        }

        return "OK"; 

      }   

      u.nick = pedacos[1];
      nicks_usados.add(pedacos[1]);

      return "OK";

    }

    if (comando.equals("/bye")){

      if (pedacos.length != 1) return "ERROR";

      return "BYE";

    }

    if (comando.equals("/join")){

      if (pedacos.length != 2) return "ERROR";

      if (u.state.equals(State.REG)) return "ERROR";

      if (u.state.equals(State.WAITING)){

        u.sala = pedacos[1];

        enviar_mensagem(u.sala, "JOINED", user, 1);

        u.state = State.ONLINE;

        return "OK";

      }

      if (u.state.equals(State.ONLINE)){

        if (pedacos[1].equals(u.sala)){

          enviar_mensagem(u.sala, "LEFT", user, 1);

          enviar_mensagem(u.sala, "JOINED", user, 1);

          return "OK";
          
        }

        enviar_mensagem(u.sala, "LEFT", user, 1);

        u.sala = pedacos[1];

        enviar_mensagem(u.sala, "JOINED", user, 1);

        return "OK";

      }

    }

    if (comando.equals("/leave")){

      if (!u.state.equals(State.ONLINE)) return  "ERROR";

      enviar_mensagem(u.sala, "LEFT", user, 1);
      
      u.sala = null;

      u.state = State.WAITING;

      return "OK";

    }

    return "ERROR";

  }

  static public boolean e_comando(String linha){

    if (linha.length() == 1 && linha.charAt(0) == '/') return true;

    if (!linha.isEmpty() && linha.charAt(0) == '/' && linha.length() >= 2 && linha.charAt(1) != '/' ) return true;

    return false;

  }

  static public void enviar_mensagem(String sala, String mensgem, SelectionKey atual, int comand)throws IOException{

    Set<SelectionKey> users = selector.keys();

    Iterator<SelectionKey> it = users.iterator();

    if (comand == 2){

      String[] pedacos = mensgem.split(" ", 3);

      String envio = pedacos[1];

      String texto = pedacos[2];

      while (it.hasNext()){

        SelectionKey user = it.next();

        if (user.channel() instanceof ServerSocketChannel){

          continue;

        }

        if (!user.isValid()) continue;

        SocketChannel answer = (SocketChannel)user.channel();

        User att = ((User) user.attachment());

        if(!envio.equals(att.nick)) continue;

        String txt_final = "PRIVATE " + ((User) atual.attachment()).nick + " " + texto;

        enviar(answer, txt_final);

        return;

      }

      return;
      
    }
     
    while (it.hasNext()){

      SelectionKey user = it.next();

      if (user.channel() instanceof ServerSocketChannel){

        continue;

      }

      if (!user.isValid()) continue;

      SocketChannel answer = (SocketChannel)user.channel();

      User att = ((User) user.attachment());

      if (!sala.equals(att.sala)){

        continue;

      }

      if (!user.equals(atual) && comand == 1){

        if (mensgem.equals("JOINED")){

          String texto = "JOINED " + ((User) atual.attachment()).nick;

          enviar(answer, texto);

        }

        if (mensgem.equals("LEFT")){

          String texto = "LEFT " + ((User) atual.attachment()).nick;

          enviar(answer, texto);

        }

        String[] pedacos = mensgem.split(" ");

        if (pedacos.length == 2 && pedacos[0].equals("NEWNICK")){

          String texto = mensgem + " " + ((User) atual.attachment()).nick;

          enviar(answer, texto);

        }

      }

      if (comand == 0){
        
        String texto = "MESSAGE " + ((User) atual.attachment()).nick + " " + mensgem;

        enviar(answer, texto); 

      }

    }

  } 

  static public void enviar(SocketChannel channel, String mensgem) throws IOException{

    try {

      ByteBuffer buffer = charset.encode(mensgem + "\n");
     channel.write(buffer);
    }catch (IOException e) {
      System.err.println("Erro a enviar para um destinatário: " + e);
    }
  }

  static public void sair(SelectionKey channel, SocketChannel sc){

    User u = (User) channel.attachment();

    try {
      if (u.state.equals(State.ONLINE))
        enviar_mensagem(u.sala, "LEFT", channel, 1);
    } catch (IOException e) {
      Socket s = (Socket) sc.socket();
       System.err.println( "Error closing socket "+s+": "+e );
    }

    nicks_usados.remove(u.nick);

    channel.cancel();

    try {
      Socket s = (Socket) sc.socket();
      System.out.println( "Closing connection to "+s );
      sc.close();
    } catch (IOException e) {
      Socket s = (Socket) sc.socket();
      System.err.println( "Error closing socket "+s+": "+e );
    } 
  }

}
