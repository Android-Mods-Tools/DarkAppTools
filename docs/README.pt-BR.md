# Dark App Tools

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · Português (Brasil) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · [Español](README.es.md)

Dark App Tools é um módulo Xposed não oficial que adiciona modo escuro ao Sesame, povo e UgreenConnect. Para cada aplicativo, você pode ativar ou desativar as alterações de aparência e escolher entre **Seguir tema do dispositivo**, **Sempre escuro** ou **Aparência clara original**.

**Requisitos:** Android 15 (API 35) ou posterior, dispositivo ARM de 64 bits (`arm64-v8a`) e um framework compatível com a Xposed API 102, como Vector ou NPatch. Não é necessário instalar nenhum outro aplicativo do Android Mods Tools.

## Instalação e atualizações

Instale ou atualize usando o APK de lançamento assinado em [GitHub Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases) ou pelo [Android Mods Manager](https://github.com/Android-Mods-Tools/AndroidModsManager). A partir da versão 0.3.0, as atualizações normais são instaladas por cima mantendo suas configurações. Se você usa a versão 0.2.x ou anterior, leia as etapas de migração abaixo antes de remover a versão antiga.

### Usando com o Vector

1. Ative o Dark App Tools no Vector e adicione ao escopo os aplicativos cuja aparência deseja alterar.
2. Abra a aba de cada aplicativo alvo no Dark App Tools, ative as alterações de aparência e escolha um tema.
3. Toque em **Informações do app alvo**, force a parada do aplicativo alvo e abra-o novamente. Não é necessário reiniciar o dispositivo nem o SystemUI.

Após uma atualização normal, não é preciso reativar o módulo. Sempre que alterar as configurações de aparência de um aplicativo alvo ou o tema do dispositivo, force a parada e reabra o aplicativo alvo. Para restaurar as cores originais, desative as alterações de aparência ou selecione **Aparência clara original**.

### Usando com o NPatch (sem root)

Testado com o [NPatch 1.1.0](https://github.com/7723mod/NPatch/releases/tag/v1.1.0) (API 102). Não requer root nem Shizuku.

**O Android rejeita atualizações por cima de APKs assinados com um certificado diferente.** Se precisar remover o aplicativo original, faça backup das configurações importantes e das informações de dispositivos antes. [Guia de instalação do NPatch](https://npatch.nkbe.top/en/guide/usage)

1. Instale a versão assinada do Dark App Tools.
2. Aplique o patch no aplicativo alvo usando o modo Local do NPatch e adicione o Dark App Tools ao escopo de módulos dele. No modo Integrado (Integrated), incorpore a mesma versão do Dark App Tools.
3. Instale o aplicativo com patch, escolha um tema no Dark App Tools e reabra o aplicativo alvo.

As telas iniciais do Sesame 3.0.266 e do povo 1.72.0-JP foram verificadas no modo Local. A versão da Google Play do UgreenConnect 1.6.0.6 carregou o módulo no modo Integrado, mas o aplicativo parou na verificação de licença própria no emulador.

## Aplicativos suportados e alterações de aparência

O módulo ajusta fundos, textos, ícones monocromáticos e ícones de interface integrados verificados para o modo escuro. Ele preserva cores com significado funcional, como os indicadores vermelho e azul-petróleo de estado dos dispositivos no Sesame e os destaques amarelos do povo.

| Aplicativo | Versões verificadas | Principais ajustes |
| --- | --- | --- |
| Sesame | 3.0.266 (versionCode 906, 951, 956, 978) | Campo de pesquisa, barras do sistema superior e inferior e tela de inicialização. No WebView, a barra de status e o fundo da janela de ponta a ponta acompanham o fundo da página. |
| povo | 1.71.0-JP, 1.72.0-JP | Um fundo opaco no perfil facilita a visualização dos itens, das setas brancas e dos ícones de edição de endereço e pagamento. Na lista de notificações, as novas linhas são recoloridas antes de aparecerem durante a rolagem. |
| UgreenConnect | 1.6.0.6 (69), 1.7.0.9 (78) | Lista de dispositivos, saída das portas do carregador, Minha Página e as telas de idioma, gerenciamento de permissões, privacidade, feedback e informações do aplicativo abertas a partir dela. |

Os testes em um dispositivo físico com Android 17 cobriram as telas iniciais do Sesame e do povo 1.71.0-JP, a lista de pacotes adicionais (toppings) e o perfil do povo, a rolagem da lista de notificações e a restauração das cores originais ao desativar. No mesmo dispositivo, também foram testados a lista de dispositivos, a Minha Página e a saída das portas do carregador no UgreenConnect 1.6.0.6. O código de renderização do povo 1.72.0-JP foi verificado em comparação com o APK original.

**As telas de inicialização do Sesame e do UgreenConnect** são desenhadas pelo Android antes de os aplicativos iniciarem. Abra o aplicativo uma vez após mudar o tema para ver as novas cores na próxima inicialização. Antes de remover o UgreenConnect do escopo do Vector, desative as alterações de aparência e abra-o uma vez para restaurar também as cores originais da tela de inicialização.

## Tela de configurações e licenças

A tela de configurações do Dark App Tools oferece suporte a todos os 10 idiomas e utiliza o tema azul padrão do Material 3 (DayNight) com alternância entre claro e escuro. A aba **Configurar / Sobre** reúne as seguintes opções e informações:

- **Material You** (ativado por padrão em dispositivos compatíveis) aplica as cores do papel de parede via Dynamic Color à tela de configurações e às prévias de cores em cada aba de aplicativo. O tema azul padrão é usado quando a opção está desativada ou quando o dispositivo não oferece suporte a Dynamic Color. As prévias são apenas amostras.
- **Licenças de código aberto** abre um catálogo em tela cheia com seções separadas para o aplicativo e para as bibliotecas de código aberto. Use a barra de pesquisa para filtrar por nome, ID, tipo de licença ou versão. Na tela de detalhes, alterne entre **Texto da licença** e **Atribuições** quando houver avisos disponíveis. Toque em **Copiar** para copiar o texto exibido.
- **Iniciar automaticamente após ligar o dispositivo** (ativado por padrão) prepara as configurações após o primeiro desbloqueio. A opção desativada salva pelo usuário é preservada; mesmo desativada, as configurações continuam disponíveis sob demanda quando cada aplicativo alvo é aberto. A inicialização automática restaura apenas recursos já configurados e não altera interruptores, permissões nem restrições da tela de bloqueio.

Qualquer inicialização que utilize configurações ou resultados de descoberta em cache aguarda o primeiro desbloqueio após a inicialização do dispositivo. Bloquear a tela novamente não repete a inicialização. O desbloqueio é detectado por evento do sistema, sem adicionar serviços persistentes nem verificações periódicas, preservando a economia de energia e a segurança com a tela apagada.

## Idiomas suportados

O aplicativo oferece suporte a 10 idiomas:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

Você pode alternar o idioma de exibição tanto pelo seletor interno do aplicativo (idioma do sistema mais todos os 10 idiomas) quanto pela configuração de idioma por aplicativo do Android 13 ou superior (`locales_config.xml`).

## Compatibilidade após atualizações e proteção contra falhas

**Após atualizar um aplicativo alvo**, abra o Dark App Tools uma vez para concluir a preparação e depois reabra o aplicativo alvo. Verifique o **Status do módulo** na aba do aplicativo correspondente.

- **As verificações de compatibilidade** usam o DexKit para inspecionar o código de renderização no APK base e nos Split APKs. O Dark App Tools armazena os resultados em cache separadamente para cada aplicativo alvo em seu próprio armazenamento e os reutiliza enquanto a configuração não mudar.
- **Em versões mais recentes dos aplicativos alvo**, ajustes em telas como o WebView do Sesame e a Minha Página do UgreenConnect continuam sendo aplicados quando a estrutura corresponde. O UgreenConnect restabelece a conexão com as configurações após uma atualização e aplica as cores selecionadas às telas padrão. Não há limite máximo fixo para a versão do Android, mas o módulo desativa qualquer recurso cujo destino não possa ser identificado de forma única. A compatibilidade com todas as atualizações de sistema operacional ou de aplicativos não é garantida.

### Proteção contra falhas (CrashGuard)

Após **três falhas confirmadas em dois minutos** no mesmo aplicativo, o CrashGuard suspende as alterações de aparência apenas para esse aplicativo. Saídas normais e recarregamentos manuais não entram na contagem.

- Para **remover a proteção manualmente**, toque em **Limpar proteção** na aba do aplicativo afetado e reabra-o.
- A proteção é **removida automaticamente** quando a versão do módulo ou do aplicativo alvo muda, ou quando uma atualização do sistema altera `Build.FINGERPRINT`.

## Migração a partir da versão 0.2.x ou do Sesame UI Tools

A versão 0.3.0 e posteriores usam o nome de pacote `net.ryuya_dev.darkapps`. O Android o instala separadamente do `dev.ryuya.sesameui` usado até a versão 0.2.x, portanto é necessário migrar suas configurações.

1. Instale o novo APK de lançamento assinado mantendo a versão antiga instalada.
2. Transfira manualmente o estado ativado e o tema do Sesame e do povo, além do idioma do Dark App Tools. Com root e ADB, você também pode usar a ferramenta auxiliar no [guia de migração (em japonês)](migration.md) para fazer backup, migrar e verificar as configurações.
3. Desative o módulo antigo no Vector e ative o novo módulo Dark App Tools.
4. Force a parada e reabra o Sesame e o povo, e verifique a aparência e o **Status do módulo**.
5. Após confirmar que a nova versão funciona corretamente, desinstale apenas o módulo antigo. Os aplicativos originais Sesame e povo continuam sendo necessários.

## Limitações e privacidade

O módulo não cobre todas as telas nem todas as implementações de renderização personalizada. Ele não inverte indiscriminadamente fotos, vídeos, banners de anúncios ou códigos QR. Fotos e conteúdos da web podem manter áreas claras. As cores de páginas web também dependem do Android System WebView e da própria página. Navegadores externos e outros aplicativos estão fora do escopo do módulo.

O aplicativo de configurações não tem permissão de rede, não envia dados de uso e não exibe anúncios. As configurações, os resultados de compatibilidade e o estado da proteção contra falhas permanecem no dispositivo. O módulo não adiciona nem altera controles de dispositivo, compras ou gerenciamento de contratos. Este é um projeto não oficial, sem vínculo com a CANDY HOUSE ou a KDDI.

## Arquivos de lançamento e especificações de compilação

Cada lançamento no GitHub inclui o APK de lançamento assinado, um ZIP com o código-fonte do commit correspondente, SHA256SUMS e os resultados da verificação de assinatura. O Dark App Tools é distribuído sob a [MIT License](../LICENSE).

- Configuração de build: `minSdk 35`, `targetSdk 37`, `compileSdk 37.2` e Android SDK Build Tools `37.0.0`.
- **Para reduzir o tamanho do APK**, a compilação inclui bibliotecas nativas apenas para `arm64-v8a` e traduções apenas para os 10 idiomas suportados. O R8 reduz o código, e o build remove recursos não utilizados e metadados desnecessários.
- **Bibliotecas JNI** são armazenadas sem compressão para carregamento direto a partir do APK. O DexKit tenta primeiro o carregador padrão (`System.loadLibrary`), depois o `nativeLibraryDir` do módulo e, por fim, `lib/<abi>/libdexkit.so` dentro do APK.

[Arquitetura e registros de validação (em japonês)](development.md) · [Ambiente de build](build-environment.md) · [Procedimentos de lançamento (em japonês)](releasing.md)
