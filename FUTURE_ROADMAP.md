# Roadmap Futuro — Hidrate-se

Propostas de melhorias de UX e novas funcionalidades documentadas para implementação futura.

---

## 1. Melhorias de UX e Funcionalidades Parcialmente Preparadas

1. **Quantidade Personalizada (Custom Amount)**
   - O layout `app/src/main/res/layout/dialog_custom_amount.xml` já existe no repositório, mas ainda não está conectado na `MainActivity`.
   - Adicionar um botão `+ Outro` (ou long-press) no dashboard para abrir o diálogo e registrar qualquer valor em ml.

2. **Desfazer / Excluir Registro do Histórico**
   - Permitir apagar um registro adicionado por engano no histórico do dia (swipe-to-delete ou botão de exclusão no `HistoryAdapter` + `Snackbar` com opção **Desfazer**).
   - Adicionar método `@Delete` no `WaterRecordDao` e recalcular total, streak, notificação permanente e widget após exclusão.

3. **Meta Manual Opcional**
   - Permitir que o usuário ative um toggle **"Usar meta personalizada"** em `SettingsActivity` para definir manualmente a meta diária em ml (útil para atletas, climas quentes ou recomendação médica), sem ficar restrito à fórmula `peso × ml/kg`.

4. **Feedback Visual ao Desbloquear Conquistas**
   - Persistir quais IDs de conquista já foram notificados ao usuário e exibir um toast/banner ou notificação discreta no momento em que uma nova medalha for desbloqueada.

5. **Indicador de Status Real das Permissões**
   - Na tela de configurações (`SettingsActivity`), mostrar um ícone de status (ativo/pendente) ao lado de **Notificações**, **Alarmes Exatos** e **Otimização de Bateria** consultando as APIs do Android em tempo real (`onResume`).

6. **Segurança Aprimorada no Backup (`.hds`)**
   - Permitir que o usuário defina uma **senha opcional** ao exportar o backup (derivando a chave AES-256 via PBKDF2 com salt aleatório), mantendo compatibilidade retroativa para restaurar backups antigos gerados com a chave padrão.

---

## 2. Novas Funcionalidades

- **Tipos de Bebida com Fator de Hidratação:** suporte a água (100%), chá/água de coco (95%), suco/leite (85–90%) e café (80%), com ícones distintos no histórico.
- **Ajuste Climático / Atividade Física:** atalho rápido no dashboard (ex.: *"Dia quente +300ml"* ou *"Treinei hoje +500ml"*) que soma um bônus temporário à meta apenas naquele dia.
- **Copos Favoritos Personalizáveis:** permitir configurar os valores dos 3 botões rápidos (ex.: garrafa de `750ml` em vez de `300ml`).
- **Integração com Health Connect (Android):** sincronizar automaticamente o consumo de água (`HydrationRecord`) com Google Fit / Samsung Health via Jetpack Health Connect.
- **Widget Extra (2x2 ou Circular) + Material You (Dynamic Color):** aproveitar `minSdk = 31` (Android 12+) para suportar cores dinâmicas do papel de parede e oferecer um segundo widget compacto com gráfico circular.
- **Exportar Relatório em CSV:** além do backup criptografado `.hds`, permitir exportar o histórico em formato CSV para análise em planilhas ou compartilhamento com nutricionista.
- **Modo "Não Perturbe" / Pausa Temporária:** botão para pausar lembretes por um período (ex.: 2 horas) sem precisar alterar os horários fixos de acordar/dormir.

---

## 3. Novas Conquistas e Progressões (Gamificação)

### Evolução de Conquistas Atuais para Séries Progressivas
- **Hidratação Expressa** *(Notificação)*: Níveis `1 / 15 / 50 / 150` vezes (`ic_bell_express_colored`).
- **Sempre à Mão** *(Widget)*: Níveis `1 / 15 / 50 / 150` vezes (`ic_widget_star_colored`).
- **Madrugador** *(05:00–08:59)*: Níveis `1 / 7 / 30 / 100` dias (`ic_day_forecast`).
- **Até a Última Gota** *(última hora antes de dormir)*: Níveis `1 / 7 / 30` dias (`ic_night_moon`).
- **Super-Hidratado** *(≥ 200% da meta)*: Níveis `1 / 5 / 15` dias (`ic_super_hydrated_colored`).

### Novas Conquistas Únicas
- **Semana Perfeita (`perfect_week`)**: 100% da meta em todos os 7 dias de uma semana calendário (Seg–Dom) — `ic_crown_colored`.
- **Fim de Semana Hidratado (`weekend_warrior`)**: 100% da meta no sábado e domingo consecutivos — `ic_weekend_sun`.
- **Ritmo Constante (`steady_pace`)**: consumo registrado em 6 horas distintas no mesmo dia — `ic_clock_rhythm`.
- **Meio-Dia no Alvo (`halfway_noon`)**: atingiu ≥ 50% da meta antes das 12:00 — `ic_noon_sun`.
- **Volta por Cima (`comeback_phoenix`)**: bateu a meta após ficar 2+ dias sem bater — `ic_bolt_comeback`.
- **Trifecta Completa (`all_sources_day`)**: usou App, Notificação e Widget no mesmo dia — `ic_gem_trifecta`.

### Nova Série Progressiva
- **Colecionador de Goles (`records_count`)**: `50 / 250 / 1.000` registros salvos — `ic_bottle_colored`.

---

## 4. Publicação na Google Play e Lembretes de Amigos (FCM)

### Publicação na Google Play
- **Conta e declarações (responsabilidade do dono):** conta de desenvolvedor (US$25), verificação de identidade, classificação etária, segurança de dados, público-alvo e declaração de permissões. Conta pessoal nova exige teste fechado com 12+ testadores por 14 dias.
- **Política de privacidade pública** (ex.: `hidratese.cloud.run/privacidade`) e **página web de exclusão de conta** (exigência do Play).
- **Ficha da loja:** descrições curta/longa, ícone 512×512, gráfico 1024×500 e 2+ capturas de tela.
- **Build de release:** keystore de release (ou Play App Signing), App Bundle `.aab` assinado, R8/minify com regras ProGuard, incremento de `versionCode`/`versionName`, e build de loja apenas com `com.mathamorim.hidratese` (sem flavor preview).
- **Firebase:** registrar o SHA-1 de release / Play App Signing para o Login com Google funcionar na loja.
- **CI:** workflow do GitHub Actions gerando o `.aab` assinado com segredos do repositório.

### Lembrete de amigos (botão "Lembrar") desativado
- O envio de push via FCM falha no Cloud Run com `cloudmessaging.messages.create` negado: o IAM do projeto é bloqueado no Starter Tier. Hoje o botão está oculto pela flag `NUDGE_SENDING_ENABLED = false` em `FriendsActivity`.
- **Caminho A:** fazer upgrade do plano e conceder `roles/firebasecloudmessaging.admin` à conta de serviço do Cloud Run; depois ativar a flag (sem mudar o servidor).
- **Caminho B (gratuito):** o servidor grava o lembrete no Firestore e o app do amigo consulta em segundo plano via WorkManager (~15 min de atraso) e exibe a notificação.
