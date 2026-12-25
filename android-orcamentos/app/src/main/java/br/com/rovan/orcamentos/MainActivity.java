package br.com.rovan.orcamentos;

import br.com.rovan.offline.OfflineActivity;

public class MainActivity extends OfflineActivity {
    @Override protected String appFolder() { return "orcamentos"; }
    @Override protected String appTitle() { return "ROVAN Orçamentos"; }
}
