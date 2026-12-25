package com.mathamorim.hidratese.util

object LegalDocuments {

    enum class DocType(val key: String) {
        TERMS_OF_USE("terms"),
        PRIVACY_POLICY("privacy"),
        OPEN_SOURCE_LICENSES("licenses")
    }

    data class Section(
        val title: String,
        val body: String
    )

    data class Document(
        val title: String,
        val subtitle: String,
        val sections: List<Section>
    )

    const val LAST_UPDATED = "25 de dezembro de 2026"

    fun parseType(key: String?): DocType =
        DocType.values().firstOrNull { it.key == key } ?: DocType.TERMS_OF_USE

    fun getDocument(type: DocType): Document = when (type) {
        DocType.TERMS_OF_USE -> Document(
            title = "Termos de Uso",
            subtitle = "Última atualização: $LAST_UPDATED",
            sections = listOf(
                Section(
                    title = "1. Finalidade e Aviso de Saúde",
                    body = "O Hidrate-se é um aplicativo de acompanhamento e bem-estar criado para ajudar você a lembrar de beber água ao longo do dia. O cálculo de meta diária (baseado em peso corporal e faixa etária) é apenas uma estimativa de referência geral e NÃO constitui aconselhamento médico, diagnóstico ou prescrição nutricional. Pessoas com restrição hídrica, condições renais, cardíacas, gestantes ou crianças devem seguir exclusivamente a orientação de um profissional de saúde."
                ),
                Section(
                    title = "2. Uso do Aplicativo e Lembretes",
                    body = "Os lembretes de hidratação dependem das permissões concedidas no sistema Android (Notificações, Alarmes Exatos e isenção de Otimização de Bateria). Restrições de economia de energia impostas pelo fabricante do aparelho podem atrasar ou silenciar notificações; cabe ao usuário revisar essas permissões nas Configurações."
                ),
                Section(
                    title = "3. Backups Locais (.hds)",
                    body = "O aplicativo permite exportar e restaurar seus dados em arquivos criptografados com extensão .hds armazenados no dispositivo. A guarda, cópia de segurança e proteção do arquivo exportado são de responsabilidade exclusiva do usuário."
                ),
                Section(
                    title = "4. Recursos Futuros Opcionais (Nuvem e Amigos)",
                    body = "Na versão atual, o Hidrate-se funciona 100% offline. Caso atualizações futuras introduzam recursos opcionais como sincronização na nuvem ou compartilhamento de progresso com amigos, tais recursos serão sempre opcionais (opt-in), exigirão aceite explícito prévio e serão acompanhados de uma nova versão destes Termos e da Política de Privacidade antes de qualquer envio de dados."
                ),
                Section(
                    title = "5. Atualizações e Propriedade",
                    body = "O aplicativo pode receber melhorias, correções e alterações de funcionalidades sem aviso prévio. Todo o código, identidade visual e conteúdo do Hidrate-se são protegidos pelas leis aplicáveis de propriedade intelectual, respeitando as licenças das bibliotecas de código aberto utilizadas."
                )
            )
        )

        DocType.PRIVACY_POLICY -> Document(
            title = "Política de Privacidade",
            subtitle = "Alinhada à LGPD (Lei nº 13.709/2018) • Atualizada em $LAST_UPDATED",
            sections = listOf(
                Section(
                    title = "1. Armazenamento 100% Local",
                    body = "O Hidrate-se respeita a sua privacidade por padrão. Todos os dados informados no aplicativo — nome, peso, data de nascimento, horários de acordar e dormir, histórico de consumo de água, preferências de tema e conquistas — são armazenados exclusivamente no seu dispositivo (banco de dados local Room e SharedPreferences). Nenhum dado pessoal é enviado para servidores externos, vendido ou compartilhado com terceiros."
                ),
                Section(
                    title = "2. Sem Anúncios e Sem Rastreadores",
                    body = "O aplicativo não exibe anúncios, não utiliza SDKs de publicidade e não realiza rastreamento comportamental ou coleta de telemetria oculta."
                ),
                Section(
                    title = "3. Permissões do Sistema e Finalidade",
                    body = "• Notificações (POST_NOTIFICATIONS): exibir lembretes periódicos e o painel fixo opcional.\n• Alarmes Exatos (SCHEDULE_EXACT_ALARM): disparar lembretes nos horários calculados.\n• Inicialização (RECEIVE_BOOT_COMPLETED): reagendar seus lembretes após reiniciar o celular.\n• Otimização de Bateria (opcional): evitar que o sistema encerre os lembretes em segundo plano."
                ),
                Section(
                    title = "4. Controle e Exclusão dos Seus Dados",
                    body = "Você tem controle total sobre suas informações: pode alterar seus dados a qualquer momento em Configurações, exportar uma cópia em arquivo .hds ou apagar permanentemente todos os registros limpando os dados do aplicativo nas configurações do Android ou desinstalando o Hidrate-se."
                ),
                Section(
                    title = "5. Futuros Recursos em Nuvem e Sociais (Opt-in)",
                    body = "Se em versões futuras forem oferecidos backup em nuvem ou funcionalidades sociais (como acompanhar se amigos estão mantendo a hidratação), a ativação dependerá de consentimento explícito do usuário. Seguindo o princípio de minimização de dados da LGPD, dados sensíveis como peso e data de nascimento nunca serão exibidos a outros usuários, e será sempre garantida a opção de revogar o compartilhamento e excluir integralmente a conta e os dados armazenados na nuvem."
                )
            )
        )

        DocType.OPEN_SOURCE_LICENSES -> Document(
            title = "Licenças de Código Aberto",
            subtitle = "Bibliotecas utilizadas no Hidrate-se",
            sections = listOf(
                Section(
                    title = "AndroidX, Room & Lifecycle",
                    body = "Copyright © The Android Open Source Project.\nLicenciado sob a Apache License, Version 2.0."
                ),
                Section(
                    title = "Material Components for Android",
                    body = "Copyright © Google LLC.\nLicenciado sob a Apache License, Version 2.0."
                ),
                Section(
                    title = "Kotlin Standard Library & Coroutines",
                    body = "Copyright © JetBrains s.r.o. e contribuidores.\nLicenciado sob a Apache License, Version 2.0."
                ),
                Section(
                    title = "MPAndroidChart",
                    body = "Copyright © Philipp Jahoda.\nLicenciado sob a Apache License, Version 2.0."
                ),
                Section(
                    title = "Google Gson",
                    body = "Copyright © Google Inc.\nLicenciado sob a Apache License, Version 2.0."
                )
            )
        )
    }
}
