// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.LinearLayout;

import app.forja.core.Pastas.Console;
import app.forja.core.movimento.JogosDeMovimento;
import dev.peanuts.ui.Sheet;

/** Jogar com a câmera no lugar do controle de movimento: a opção na página dos jogos que a aceitam. Quem lê a câmera, com o jogo aberto, é app.forja.wiiu.Movimento */
public final class Camera {
    private Camera() {}
    static final int PEDIDO = 7;
    private static final String LIGADA = "camera", MAO = "camera-mao";

    public static boolean serve(String nome) { return JogosDeMovimento.wiiu(nome); }
    /** Só o que a pessoa ligou neste jogo: não há um valor para todos */
    public static boolean ligada(Context c, String jogo) { return "1".equals(WiiU.opcoes(c).proprio(jogo, LIGADA)); }
    public static boolean direita(Context c, String jogo) { return !"esquerda".equals(WiiU.opcoes(c).proprio(jogo, MAO)); }
    private static boolean pode(Context c) { return c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED; }

    static void cartao(Activity a, LinearLayout pagina, JogosMais.Jogo j, Runnable refaz) {
        if (j.console != Console.WIIU || !serve(j.nome) || !a.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) return;
        LinearLayout c = Tela.cartao(pagina, "Movimento");
        boolean on = ligada(a, j.chave) && pode(a);
        Tela.linha(c, "eye", "Jogar com a câmera", "A câmera vê a sua mão e faz o papel do Wii Remote. A imagem é lida no aparelho e não é gravada nem enviada. Muda ao abrir o jogo de novo", null).toggle(a, on, (x, liga) -> {
            if (liga && !pode(a)) { a.requestPermissions(new String[] {Manifest.permission.CAMERA}, PEDIDO); return; }
            WiiU.opcoes(a).escreve(j.chave, LIGADA, liga ? "1" : null);
            refaz.run();
        });
        if (!on) return;
        boolean d = direita(a, j.chave);
        Tela.linha(c, "controller", "Mão que segura o controle", d ? "Direita" : "Esquerda", x -> new Sheet(a).setTitle("Mão que segura o controle").setSingleChoiceItems(new String[] {"Direita", "Esquerda"}, d ? 0 : 1, (q, w) -> {
            WiiU.opcoes(a).escreve(j.chave, MAO, w == 0 ? null : "esquerda"); q.dismiss(); refaz.run();
        }).setNegativeButton("Cancelar", null).show());
    }

    /** A resposta da pessoa ao pedido do Android */
    static void resposta(Activity a, JogosMais.Jogo j, Runnable refaz) {
        if (pode(a)) WiiU.opcoes(a).escreve(j.chave, LIGADA, "1");
        else if (!a.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
            new Sheet(a).setTitle("A câmera está sem permissão").setMessage("O Android não vai perguntar de novo. Para ligar, abra as permissões do Forja e deixe usar a câmera durante o uso do app.")
                    .setPositiveButton("Abrir as permissões", (d, w) -> a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.getPackageName(), null)))).setNegativeButton("Fechar", null).show();
        refaz.run();
    }
}
