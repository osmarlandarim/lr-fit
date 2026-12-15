# LR-FIT

App para registrar treinos de musculação: importa a ficha da treinadora em PDF, guia a execução série a série e mostra a evolução de carga.

> **LR-FIT é um nome provisório.** O nome definitivo será decidido antes da publicação (fim da Fase 1).
> O ID do pacote Android fica em `gradle.properties` (`lrfit.applicationId`) e **deve ser definido antes de criar o app no Play Console** — depois disso ele não muda.

A especificação completa está no documento "LR-FIT — Especificação do aplicativo".

## Estrutura

```
lr-fit/
├── shared/        Kotlin Multiplatform: modelos e regras de negócio (Android, JVM, iOS)
├── androidApp/    App Android em Jetpack Compose
├── supabase/
│   ├── migrations/  schema, RLS e buckets do Storage
│   └── seed.sql     catálogo: 15 músculos, 9 tipos de dia, 54 exercícios
└── gradle/        versões (libs.versions.toml) e wrapper
```

Previstos nas próximas fases: `wearApp/` (Galaxy Watch, v1.1), `iosApp/` (v2) e `supabase/functions/` (importação de PDF e Strava).

## O que já existe

| Parte | Conteúdo |
| --- | --- |
| `shared` | Modelos (Exercício, Série, Sessão…), carga da última vez (RF04), recordes e 1RM de Epley, mapa muscular (RF14). 11 testes. |
| `androidApp` | Tela inicial com treino de exemplo, carga da última vez e músculos trabalhados; recebe PDF pelo menu Compartilhar. |
| `supabase` | 15 tabelas do modelo de dados, RLS por usuário, criação automática do perfil no cadastro, buckets privados `fichas-pdf` e `fotos-progresso`. |

## Requisitos

- Android Studio (usa o JDK embutido em `C:\Program Files\Android\Android Studio\jbr`)
- Android SDK com a plataforma 37.1 (o Gradle baixa sozinho se faltar)
- Para o backend local: Docker Desktop + Supabase CLI (`npx supabase ...`)

Versões: Gradle 9.6.0, Android Gradle Plugin 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00, minSdk 26.

## Comandos

```bash
# Testes das regras de negócio (JVM + Android host)
./gradlew :shared:allTests

# APK de debug (androidApp/build/outputs/apk/debug/)
./gradlew :androidApp:assembleDebug

# Instalar no celular conectado por USB
./gradlew :androidApp:installDebug
```

No terminal fora do Android Studio, aponte o `JAVA_HOME` para o JDK do Android Studio:

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"   # Git Bash
```

### Backend na nuvem (Supabase)

Projeto `lr-fit`, região São Paulo (`sa-east-1`), ref `zvpowhclpvdukgjyekyo`.
URL da API: `https://zvpowhclpvdukgjyekyo.supabase.co`. As 4 migrações de `supabase/migrations` e o `seed.sql` já foram aplicados.
Toda mudança de schema entra primeiro como nova migração nesta pasta.

### Backend local (Supabase)

```bash
npx supabase init        # cria supabase/config.toml (mantém migrations e seed)
npx supabase start       # sobe Postgres, Auth e Storage no Docker
npx supabase db reset    # aplica migrations + seed.sql
```

## Próximos passos (Fase 0 → Fase 1)

- [ ] Criar o projeto no Supabase e configurar o login (e-mail + Google)
- [ ] Banco local (SQLDelight) e sincronização com o Supabase no `shared`
- [ ] Telas: login, perfil, ficha, sessão de treino com cronômetro de descanso
- [ ] Edge Function `import-pdf` (Claude API) e tela de revisão da importação
- [ ] Definir o `applicationId` definitivo e neutro
