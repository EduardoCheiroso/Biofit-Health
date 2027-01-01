**Biofit-Health**  
Aplicativo Android nativo (Kotlin + Jetpack Compose + Material 3) para acompanhamento pessoal de musculação, calistenia, dieta, corrida, natação, medidas corporais e calendário de treinos, projetado com foco em privacidade **100% offline-first** (com verificação de atualizações sob demanda) e baixo consumo de recursos.  
A ideia criativa e as direções de produto e UX foram definidas por um humano; todo o código e a programação foram desenvolvidos com apoio de Inteligência Artificial (Gemini Neon, em esforço médio). As atualizações são lançadas apenas quando há novas implementações ou correções de bugs relevantes, após um período de testes.  
**Principais características**  
- **100% Offline-First e Privado:** todos os dados ficam armazenados exclusivamente no dispositivo (SQLite via Room). Sem criação de conta, sem nuvem obrigatória, sem anúncios e sem rastreadores.  
- **Treinos e Rotinas:** catálogo offline de exercícios (`free-exercise-db` + `MoveKit`), séries, cargas (kg/lb), recordes pessoais, histórico completo, cronômetro de descanso em primeiro plano e Mapa Muscular 2D nativo.  
- **Dieta offline:** Tabela Brasileira de Composição de Alimentos (**TACO — 4ª edição**, 597 alimentos), alimentos próprios, receitas e planejador diário de refeições.  
- **Corrida, Passos e Natação:** rastreamento GPS offline sem Google Play Services, treinos intervalados estruturados com alertas de áudio, ritmo alvo e métricas de piscina.  
- **Backup e Portabilidade:** exportação/restauração completa em `.json`, backup semanal automático em pasta local (SAF/WorkManager) e importação/exportação em `.csv` (incluindo importação do Hevy).  
- **Verificação manual de atualizações:** sem conexões automáticas ao abrir o app. A consulta ao GitHub Releases ocorre **apenas** quando o usuário clica explicitamente em **"Verificar atualizações"** nas Configurações (pode ser desativada na compilação para o F-Droid).  
**Aviso Legal e de Saúde**  
***Importante:*** *O Biofit-Health tem caráter estritamente* ***informativo, educacional e de registro pessoal***. *Ele* ***não substitui*** *consulta, avaliação, diagnóstico ou prescrição de* ***médico, nutricionista ou profissional de Educação Física***. *Procure orientação profissional qualificada antes de iniciar ou modificar rotinas de exercícios ou planos alimentares.*  
**Privacidade e Permissão de Internet**  
- Nenhum dado pessoal, métrica de saúde ou telemetria é enviado para servidores externos.  
- A permissão `android.permission.INTERNET` é utilizada **exclusivamente** quando o usuário toca manualmente em **Configurações → Verificar atualizações** para consultar a API pública de releases do GitHub (`GET .../releases/latest`) e abrir a página da release no navegador.  
- O app não solicita `REQUEST_INSTALL_PACKAGES` e não baixa nem instala APKs automaticamente.  
**Nota sobre o Desenvolvimento**  
Este projeto foi idealizado, revisado e testado por Eduardo Cheiroso, seguindo boas práticas de arquitetura Android nativa, testes unitários e transparência de licenças.  
**Como compilar**  
**Requisitos**  
- JDK 17  
- Android SDK (API 34 / `compileSdk = 34`, `minSdk = 26`)  
**Compilação local (debug e testes)**  
```  
./gradlew testDebugUnitTest  
 ./gradlew assembleDebug  
   
```  
**Compilação Release (GitHub)**  
Para assinar localmente, crie um arquivo `keystore.properties` na raiz (ignorado pelo `.gitignore`) com `storeFile`, `storePassword`, `keyAlias` e `keyPassword`, e execute:  
```  
./gradlew assembleRelease  
   
```  
O APK será gerado em `app/build/outputs/apk/release/Biofit-Health-v<versão>.apk`.  
**Compilação para F-Droid (sem checagem de atualização via GitHub)**  
A flag `ENABLE_GITHUB_UPDATE_CHECK` pode ser desativada sem alterar código-fonte passando a propriedade Gradle:  
```  
./gradlew assembleRelease -PenableGithubUpdateCheck=false  
   
```  
*(O projeto também já inclui limites conservadores de memória em `gradle.properties` para compilar de forma estável em máquinas com 4 GB de RAM.)*  
**Licenças e Créditos**  
- Código-fonte do Biofit-Health: **GNU General Public License v3.0 (GPL-3.0)** — veja [`LICENSE`.](LICENSE "LICENSE")  
- Créditos completos e licenças de bases de dados e bibliotecas de terceiros: veja [`NOTICE` e a tela **Ajuda / Créditos** dentro do aplicativo.](NOTICE "NOTICE")  
