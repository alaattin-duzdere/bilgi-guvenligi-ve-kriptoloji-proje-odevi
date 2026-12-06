package securechat.handler;

import securechat.core.ChannelFactory;
import securechat.core.Connection;
import securechat.core.ConnectionHandler;
import securechat.core.MessageChannel;
import securechat.protocol.Message;

import java.util.Optional;

public final class EchoHandler implements ConnectionHandler {

    private final ChannelFactory channels;

    public EchoHandler(ChannelFactory channels) {
        this.channels = channels;
    }

    @Override
    public void handle(Connection connection) throws Exception {
        MessageChannel channel = channels.create(connection);
        Optional<Message> message;
        while ((message = channel.receive()).isPresent()) {
            channel.send(message.get());
        }
    }
}


//Kararlar şu şekilde :
//İstemci kimliğini sunucu verecek, istemciye bir sessiion token verilecek
//Başka bir istemci ile iletişim kurulurken önce bir  iletişim talebi kurulacak
//Asıl soru şu : İstemcilerin sunucuya olan bağlantıları nasıl ? Bağlantı sürekli mi açık yoksa  sadece veri gönderilirken mi ?
//Bağlantısı olmayan bir kullanıcıya gönderilen veri ne olacak ?