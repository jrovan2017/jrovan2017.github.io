package br.com.rovan.campo;

import br.com.rovan.offline.OfflineActivity;

public class MainActivity extends OfflineActivity {
    @Override protected String appFolder() { return "campo"; }
    @Override protected String appTitle() { return "ROVAN Técnico em Campo"; }
}
