<!--suppress HtmlDeprecatedAttribute, HttpUrlsUsage -->

<div align="center">
  <p>
    <picture>
      <source srcset="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/app/src/main/res/mipmap-night/ic_launcher.png?raw=true" media="(prefers-color-scheme: dark)" />
      <img src="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/app/src/main/res/mipmap/ic_launcher.png?raw=true" alt="autojs6-plugin-three-stone-ai-ic-launcher" border="0" width="128" />
    </picture>
  </p>

  <p>Plugin IA unifié. LiteRT-LM reste local; les cibles en ligne sont toujours choisies explicitement</p>

  <p>
    <a href="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/releases"><img alt="GitHub release (latest by date)" src="https://img.shields.io/github/v/release/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI?label=Release"/></a>
    <a href="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/issues"><img alt="GitHub closed issues" src="https://img.shields.io/github/issues/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI?color=A24232&label=Issues"/></a>
    <a href="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/LICENSE"><img alt="GitHub License" src="https://img.shields.io/github/license/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI?color=534BAE&label=License"/></a>
  </p>
</div>

******

### Langues

******

Le fichier README.md actuel prend en charge les langues suivantes:

- [简体中文 [zh-Hans]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-zh-Hans.md)
- [繁體中文 (香港) [zh-Hant-HK]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-zh-Hant-HK.md)
- [繁體中文 (台灣) [zh-Hant-TW]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-zh-Hant-TW.md)
- [English [en]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-en.md)
- Français [fr] # actuel
- [Español [es]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-es.md)
- [日本語 [ja]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-ja.md)
- [한국어 [ko]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-ko.md)
- [Русский [ru]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-ru.md)
- [العربية [ar]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-ar.md)

******

### Introduction

******

3-Stone AI est le plugin officiel de génération de texte IA pour AutoJs6. Il exécute les modèles LiteRT-LM importés par l'utilisateur sur un backend CPU explicitement choisi ou sur un GPU compatible, et appelle également les services OpenAI, Anthropic, Gemini, DeepSeek, OpenRouter et OpenAI Compatible configurés par l'utilisateur. AI Provider V2 expose directement ces cibles locales et en ligne dans un catalogue unifié; chaque requête sélectionne une cible explicite, et les cibles locales fonctionnent sans accès réseau ni envoi de données. Les réglages du plugin gèrent les identifiants chiffrés, la cible par défaut (en ligne ou locale), les réseaux facturés et les tests de connexion explicites.

******

### Fonctions

******

- Importer un paquet de modèle `.litertlm` avec le sélecteur système Android et conserver une copie vérifiée dans le stockage privé de l'application.
- Télécharger en une étape, depuis le catalogue intégré, un modèle LiteRT Community recommandé, épinglé et sans authentification: il est écrit dans le stockage privé de l'application et importé automatiquement après vérification exacte de la taille et du SHA-256. Un modèle en cours de téléchargement apparaît comme une carte dans la section "Modèles locaux", avec progression, pause, annulation et nouvelle tentative en cas d'échec, et un téléchargement interrompu reprend à partir de la partie déjà reçue; la confirmation indique la mémoire minimale du modèle et avertit si l'appareil en a moins.
- Contrôler le stockage privé avant d'ouvrir le sélecteur, afficher le budget d'import actuel et l'espace estimé de la copie privée, puis revérifier le fichier sélectionné avant la copie.
- Créer des requêtes de génération locale avec un historique system, user et assistant en texte brut.
- Transmettre `temperature`, `topK`, `topP` et `maxTokens` depuis `ai.ask`, `ai.chat` et `ai.stream` d'AutoJs6 jusqu'à LiteRT-LM.
- Contraindre nativement la sortie avec JSON Schema de LiteRT-LM via `structuredJson` et `responseSchema` d'AutoJs6; les valeurs complètes restent du texte JSON pour `JSON.parse`.
- Rapporter les nombres exacts de tokens d'entrée, de sortie et totaux de LiteRT-LM, ainsi que la durée de génération côté fournisseur, via `ai.chat().usage` et les événements usage du streaming.
- Conserver le contexte multi-tour dans une seule Conversation native LiteRT-LM via `ai.session` d'AutoJs6, en envoyant uniquement le nouveau prompt utilisateur aux tours suivants.
- Réutiliser l'Engine initialisé selon le SHA-256 du modèle afin d'éviter un nouveau démarrage à froid pour les requêtes consécutives sur le même modèle.
- Initialiser facultativement chaque modèle importé une fois, conserver son état Disponible/Incompatible et relancer la vérification depuis le gestionnaire de modèles.
- Transmettre les chunks de texte dans l'ordre avec une contre-pression par credits et publier un seul état terminal terminé, échoué ou annulé.
- Lister, renommer, vérifier et supprimer les modèles importés dans la section "Modèles locaux", chaque carte indiquant l'espace occupé par le modèle; supprimer un modèle supprime aussi le cache du moteur LiteRT-LM créé lors de son premier chargement. "Nettoyer les fichiers non référencés" récupère les fichiers de modèle non référencés, les caches de moteur restants et les pièces jointes qui ne servent plus.
- Sélectionner explicitement le backend `cpu`, `gpu` ou `npu` via AutoJs6; CPU est utilisé par défaut, GPU seulement après une sonde de chargement OpenCL, et NPU est signalé indisponible car son runtime EAP n'est pas inclus.
- Gérer les services en ligne intégrés et personnalisés, les identifiants Android Keystore, la cible par défaut unique (un modèle en ligne ou local), les réseaux facturés et les tests de connexion explicites et limités dans Paramètres > Modèles et services. Les services se modifient sur la page plein écran "Détails du service": chaque service peut contenir plusieurs modèles, que l'on réordonne par glisser-déposer et parmi lesquels on choisit un modèle préféré, et les modifications ne sont enregistrées qu'avec la coche.
- Définissez jusqu'à 16 en-têtes de requête personnalisés par service dans "En-têtes de requête" sur la page de détails du service; chaque valeur est une valeur fixe, une valeur secrète ou "Générée par conversation" (dérivée du service et de la conversation, donc identique pendant toute la conversation). Des préréglages sont fournis pour Session OpenCode Go, Attribution OpenRouter, Helicone et Cloudflare AI Gateway; lorsque l'adresse du service est sur opencode.ai sans en-tête de session, ou que le service renvoie MissingSessionID, un moyen de l'ajouter est proposé. Les en-têtes envoyés par le plugin lui-même ou gérés par la connexion HTTP ne sont pas personnalisables; User-Agent remplace la valeur par défaut, et anthropic-beta est fusionné avec la valeur du plugin. Les en-têtes de requête s'appliquent automatiquement avec la configuration du service et ne sont pas exposés aux scripts.
- Associer chaque conversation du lanceur à un instantané de cible locale ou en ligne; un nouveau chat est recommandé lors du changement d'une conversation remplie, et continuer exige une confirmation explicite enregistrée.
- Enregistrer la cible, le fournisseur, le modèle et la localité réellement utilisés pour chaque réponse de l'assistant; la régénération réutilise exactement cette cible, échoue explicitement si son identité change ou si elle devient indisponible, sans repli silencieux sur la cible actuelle.
- Maintenir les échecs de génération locale et cloud dans la cible sélectionnée: le chat du lanceur ajoute une raison bornée sans données sensibles, indique qu'aucun repli entre frontières n'a eu lieu et propose un changement manuel explicite de cible sans supprimer la sortie partielle.
- Appels natifs aux outils pour les cibles en ligne compatibles OpenAI, Anthropic Messages et Gemini GenerateContent, avec arguments en streaming, appels parallèles et reprise après résultats.
- Entrée JPEG/PNG et résultats visuels des outils via AI Provider 2.1 négocié, avec réglage par modèle.
- Actualiser les modèles prédéfinis en ligne depuis le catalogue public du projet sur GitHub. La mise à jour automatique est activée par défaut et vérifie une fois toutes les 24 heures à l'ouverture de la page "Modèles et services"; le menu de la section "Services en ligne" permet de la désactiver ou d'actualiser manuellement. Elle respecte le réglage des réseaux facturés, conserve la liste en cache ou intégrée hors ligne ou en cas d'échec, et laisse les services enregistrés et les ID personnalisés inchangés.
- Regrouper les modèles prédéfinis par fournisseur et élargir le choix OpenRouter avec Qwen, Kimi, GLM, Grok, Meta et MiniMax, en conservant les ID exacts.
- Unifier les réglages avec des groupes plats, des lignes cohérentes et des dialogues arrondis centrés. La langue, le mode nuit, la couleur et l'icône ne changent qu'après validation; Annuler conserve les valeurs enregistrées. La couleur suit AutoJs6 par défaut et propose une palette commune, une saisie HEX/RGB et un aperçu local. Les fonds neutres restent stables et les contrôles suivent le thème. L'icône utilise le mode adaptatif automatique par défaut, tout en préservant les choix explicites lors des mises à jour.
- L'accueil des paramètres ne garde que les réglages d'apparence et cinq entrées: "Conversation", "Modèles et services", "Voix", "Confidentialité et autorisations" et "Mises à jour et à propos". Chaque réglage n'apparaît qu'à un seul endroit, et l'historique des versions se trouve dans "Mises à jour et à propos". Le menu et le panneau latéral de la discussion mènent aux réglages des modèles par "Paramètres"; ouvrir les paramètres du plugin depuis AutoJs6 mène directement à "Modèles et services", et Retour ramène à l'accueil des paramètres.
- La génération des réponses ne dépend plus de l'écran de discussion: elle continue pendant la rotation de l'écran ou le changement de mode sombre, de langue ou de taille du texte des messages, et une réponse terminée pendant que vous avez quitté la discussion s'affiche en entier à votre retour (une réponse est encore perdue si le système arrête le processus de l'application). Appuyer sur "Arrêter", créer ou changer de conversation, changer de modèle ou supprimer des messages coupe la requête en ligne en moins de 1 seconde, et une réponse arrêtée ne compte plus dans l'utilisation.
- Les services en ligne peuvent définir un effort par défaut (Par défaut, Faible, Moyen, Élevé, Très élevé ou Maximal; avec "Par défaut", le modèle décide), et les services Anthropic peuvent activer le mode rapide par défaut (réponses plus rapides, mais plus chères); les deux peuvent être modifiés pour la conversation en cours seulement, et la modification est enregistrée avec elle. Si un modèle ne prend pas en charge le niveau choisi, le niveau inférieur le plus proche est utilisé. Les scripts qui appellent l'IA via l'interface du plugin n'utilisent pas ces deux réglages.
- Changer de modèle ouvre un panneau depuis le bas: les favoris sont dans le groupe "Favoris" en haut et les autres sont groupés par service, chaque modèle n'apparaissant qu'une fois; les résultats de recherche ne sont pas groupés; chaque ligne indique son service en dessous (la taille du fichier pour les modèles locaux) et des étiquettes pour l'entrée d'images, le raisonnement et le mode rapide; le panneau modifie aussi l'effort et le mode rapide de la conversation en cours, et "Gérer les modèles et services" en bas ouvre les paramètres des modèles. La barre en haut de la discussion affiche l'effort et le mode rapide de la conversation en cours.
- Affiche le raisonnement du modèle (Claude 5 et versions plus récentes, Gemini 2.5 et versions plus récentes, ainsi que les services compatibles OpenAI qui renvoient leur raisonnement, comme DeepSeek): pendant la génération, le raisonnement s'affiche en direct dans une carte au-dessus de la réponse, puis se réduit à "Réflexion pendant N s"; un appui l'ouvre ou la ferme. Les options "Afficher le raisonnement pendant la génération" et "Réduire le raisonnement à la fin" sont activées par défaut. Le raisonnement est enregistré avec la conversation, mais il n'est ni lu à voix haute, ni pris en compte par la recherche ou la copie, et les scripts ne le reçoivent pas.
- Touchez "+" à gauche du champ de saisie pour ajouter des pièces jointes, jusqu'à 20 par message: les images se choisissent dans le sélecteur de photos du système (les images trop grandes sont réduites) et vont aux modèles dont "Entrée d'images" est activée; les fichiers texte UTF-8 (txt, md, json, csv, fichiers de code, etc.) sont envoyés comme texte; les PDF vont aux services dont le fournisseur est Anthropic ou Gemini. Les modèles locaux n'acceptent pas encore de pièces jointes, et celles que le modèle actuel n'accepte pas sont estompées et ne peuvent pas être envoyées. Les pièces jointes sont enregistrées avec le message, qui affiche une vignette ou le nom du fichier; touchez-en une pour l'ouvrir dans une autre application. Les tours suivants renvoient les pièces jointes précédentes dans la limite du contexte et ne donnent au modèle que le nom des fichiers qui ne tiennent pas.
- Régénérer une réponse ou modifier et renvoyer un message crée une nouvelle version de cet échange au lieu de supprimer la suite de la conversation: "< 2/3 >" sous la réponse change de version, les messages suivants changent avec elle, et une conversation rouverte affiche la dernière version choisie. La recherche, l'export, la lecture à voix haute, les statistiques d'utilisation et la suite de la conversation n'utilisent que la version affichée.
- Une conversation peut être exportée avec "Exporter en Markdown" (vous choisissez l'emplacement dans la boîte d'enregistrement du système, et les autres lecteurs Markdown affichent correctement le fichier) ou partagée avec "Partager en image" (une image longue dessinée comme la page de discussion, partagée par la feuille de partage du système), depuis le menu de la page de discussion ou par un appui long sur une conversation dans le panneau latéral. Seules les versions affichées sont exportées; si la conversation contient du raisonnement, il vous est demandé s'il faut l'inclure, et il est exclu par défaut.
- L'historique des conversations utilise le format v6, qui enregistre aussi l'effort et le mode rapide de chaque conversation, le raisonnement et sa durée pour chaque réponse, ainsi que les informations des pièces jointes et les autres versions des messages; les conversations enregistrées par la version 1.5.0 et les précédentes s'ouvrent toujours. Après un retour à la version 1.6.0 ou antérieure, seules les versions affichées à ce moment restent visibles: l'ancienne version supprime les autres versions de toutes les conversations dès qu'elle ouvre la page de discussion, et une nouvelle mise à niveau ne peut pas les récupérer.
- Un micro dans le champ de saisie: touchez-le pour dicter, et le texte reconnu est inséré au curseur pour que vous le vérifiiez avant l'envoi; si 3-Macaw Speech est installé, il dicte en direct dans le champ de saisie, le texte gris apparaissant à mesure que vous parlez, chaque phrase devenant définitive pendant que l'écoute continue, jusqu'à ce que vous le touchiez de nouveau. Un appui long lance une conversation vocale qui envoie ce que vous dites et écoute à nouveau après la lecture de la réponse; si 3-Macaw Speech est installé, aucun tour n'ouvre d'écran de reconnaissance, et un tour dont le micro est occupé ou dont le modèle de reconnaissance manque utilise la fenêtre.
- Lecture des réponses à voix haute: appuyez longuement sur une réponse et choisissez "Lire à voix haute", ou activez "Lire les réponses à voix haute" dans Paramètres > Voix pour entendre les nouvelles réponses pendant leur génération. Les marques de titre et de liste ne sont pas lues, et un bloc de code ou un tableau est annoncé en une phrase. La langue de lecture suit la réponse: sa première phrase décide, si bien que le chinois, le japonais, le coréen, le russe et l'arabe sont lus avec une voix de cette langue, tandis que l'anglais et les autres textes en alphabet latin utilisent la langue de l'application si elle s'écrit aussi en alphabet latin (comme le français ou l'espagnol), et l'anglais sinon; sans voix pour cette langue sur le téléphone, la langue de l'application est utilisée.
- Répond au `VOICE_COMMAND` de l'assistant numérique de 3-Macaw Speech: maintenez le bouton marche, parlez et touchez "3-Stone AI"; la question est envoyée dans une nouvelle conversation et la réponse lue à voix haute.
- Activation vocale (nécessite 3-Macaw Speech 1.6.0 ou version ultérieure): activez "Écoute permanente" dans Paramètres > Voix, puis dites un mot d'activation (par défaut "小石小石" et "Hey Stone") suivi de votre question, sans ouvrir l'application d'abord. Téléphone déverrouillé, la discussion s'ouvre, la question est envoyée dès que vous avez fini et une conversation vocale suit; écran verrouillé ou éteint, la question est envoyée et la réponse lue à voix haute en arrière-plan. Une nouvelle activation dans les 5 minutes poursuit la même conversation, et dire le mot d'activation pendant l'attente ou la lecture d'une réponse l'interrompt. La durée d'écoute, l'écoute uniquement pendant la charge, les mots d'activation et la sensibilité sont réglables; voir "Activation vocale" plus bas.

******

### Voix

******

La dictée et la lecture utilisent les interfaces système d'Android (`RecognizerIntent` et `TextToSpeech`), et, si 3-Macaw Speech est installé, directement ses sessions de dictée. 3-Stone AI n'enregistre jamais l'audio lui-même et ne demande pas l'autorisation du micro. Si 3-Macaw Speech est installé, "Privilégier 3-Macaw Speech" dans Paramètres > Voix est activé par défaut: toucher le micro dicte en direct dans le champ de saisie. Le texte pas encore définitif est en gris, chaque phrase devient définitive après une pause d'environ une seconde et l'écoute continue, vous pouvez donc dire plusieurs phrases d'affilée; elle s'arrête quand vous touchez de nouveau le micro (c'est alors un bouton d'arrêt), après 15 secondes sans parole ou au bout de 5 minutes. Un appui long sur le micro lance une conversation vocale qui n'ouvre plus d'écran de reconnaissance à aucun tour: ce que vous dites s'affiche en gris à la fin du champ de saisie, chaque phrase est envoyée dès que vous la terminez, l'écoute reprend après la lecture de la réponse, et 8 secondes sans parole y mettent fin; touchez le micro pendant l'écoute pour envoyer aussitôt ce que vous avez dit. Quitter la discussion, envoyer ou changer de conversation arrête la dictée, et le texte non envoyé reste dans le champ de saisie. Quand le micro est utilisé par une autre application (par exemple l'écoute permanente des versions de 3-Stove Agent antérieures à la 1.5.0) ou qu'aucun modèle de reconnaissance n'est encore téléchargé, cette fois-là ouvre plutôt la fenêtre de reconnaissance de 3-Macaw Speech; sans l'autorisation du micro, son écran d'autorisation s'ouvre. La lecture utilise ses voix hors ligne. Sinon, ou avec l'option désactivée, l'application de reconnaissance du téléphone et le moteur de synthèse vocale par défaut sont utilisés, et chaque dictée et chaque tour d'une conversation vocale ouvrent l'écran de reconnaissance. Pendant la lecture d'une réponse, touchez la barre d'état au-dessus du champ de saisie pour l'interrompre et parler aussitôt, ou utilisez son bouton pour quitter.

- **Plusieurs applications de reconnaissance vocale demandent un choix à chaque fois?** Laissez "Privilégier 3-Macaw Speech" activé pour utiliser directement 3-Macaw Speech. Désactivé, le système décide, et vous pouvez définir une application par défaut dans le sélecteur du système.
- **Des pauses entre les phrases sur un téléphone lent?** Certaines voix (comme MeloTTS et Kokoro) synthétisent moins vite qu'elles ne parlent sur les téléphones lents. Choisissez AISHELL-3, Piper ou Matcha comme voix par défaut dans 3-Macaw Speech.
- **Une réponse en anglais est lue en un instant, presque sans son?** Avec une langue d'application qui ne s'écrit pas en alphabet latin (comme le chinois), les réponses en anglais demandent une voix anglaise; si le téléphone n'a qu'une voix chinoise (comme AISHELL-3 dans 3-Macaw Speech), c'est elle qui les lit, et elle saute les mots anglais. Téléchargez une voix anglaise ou chinois-anglais dans 3-Macaw Speech.
- **Le micro indique qu'aucun modèle de reconnaissance n'est installé?** La fenêtre de 3-Macaw Speech vous guide pour en télécharger un; d'ici là, 3-Stone AI ne passe pas de lui-même à une autre application. Désactivez "Privilégier 3-Macaw Speech" pour en utiliser une autre en attendant.
- **3-Macaw Speech est installé, pourquoi un écran de reconnaissance s'ouvre-t-il encore parfois?** Quand le micro est utilisé par une autre application (par exemple l'écoute permanente des versions de 3-Stove Agent antérieures à la 1.5.0), qu'aucun modèle de reconnaissance n'est encore téléchargé ou que 3-Macaw Speech est momentanément injoignable, cette fois-là utilise sa fenêtre de reconnaissance: la fenêtre met en pause l'écoute de l'autre application et vous guide pour télécharger un modèle, et la fois suivante la dictée en direct est de nouveau essayée en premier. À partir de 3-Stove Agent 1.5.0 (avec 3-Macaw Speech 1.6.0 ou version ultérieure), son écoute permanente cède le micro d'elle-même et aucun écran de reconnaissance ne s'ouvre. La dictée en direct nécessite AutoJs6 installé sur le téléphone; Paramètres > Voix indique si elle fonctionne et, sinon, pourquoi.
- **La dictée en direct et la conversation vocale continuent-elles en arrière-plan?** Non. Elles ne fonctionnent que lorsque la discussion est à l'écran et s'arrêtent si vous passez à une autre application, verrouillez l'écran ou recevez un appel; le texte déjà affiché reste dans le champ de saisie. De retour dans la discussion, touchez ou appuyez longuement sur le micro pour reprendre. Pour poser des questions écran verrouillé ou pendant que vous utilisez d'autres applications, utilisez l'"Activation vocale" plus bas.
- **Comment poser une question via l'assistant numérique de 3-Macaw Speech?** Définissez 3-Macaw Speech comme assistant numérique par défaut, maintenez le bouton marche (ou accueil), parlez, puis touchez "3-Stone AI" sur la carte du résultat. 3-Stone AI ouvre une nouvelle conversation, envoie aussitôt la question et lit la réponse; déverrouillez d'abord le téléphone s'il est verrouillé. Moins de 10 secondes après une question précédente de ce type, le texte est seulement placé dans le champ de saisie et n'est pas envoyé.
- **Où va le texte reconnu?** Au modèle sélectionné, comme un texte saisi; un modèle en ligne l'envoie à son fournisseur. 3-Macaw Speech fonctionne entièrement hors ligne; les autres applications de reconnaissance ou de synthèse peuvent utiliser le réseau.
- **Un script AutoJs6 qui appelle un modèle local échoue avec `BINDER_DIED`?** Le système a arrêté, faute de mémoire, le service de 3-Stone AI qui répond aux scripts pendant qu'il chargeait le modèle. Gemma 4 E4B occupe environ 4,4 Go de mémoire en fonctionnement, E2B environ 2 Go; si vous venez d'utiliser un modèle local dans 3-Stone AI, la discussion rend d'abord sa copie, mais avec beaucoup d'applications ouvertes la mémoire restante peut rester insuffisante. Fermez quelques applications puis réessayez (cela fonctionne en général une fois la mémoire libérée par le système), redémarrez le téléphone et réessayez si l'échec persiste, ou utilisez un modèle plus petit.

Les scripts peuvent composer les mêmes questions et réponses parlées avec le module `speech` d'AutoJs6 (fourni par 3-Macaw Speech) et le module `ai`, sans l'interface de 3-Stone AI: `speech.listen` écoute une phrase, `ai.chat` ou `ai.stream` génère la réponse, et `speech.speak` la lit. L'exemple ci-dessous arrête l'écoute après la première phrase:

```js
let session = speech.listen({ timeoutMillis: 8000 });
session.on('final', () => session.stop());
session.on('end', () => {
    let question = session.result();
    console.log('Heard:', question);
    if (!question) return;
    ai.chat(question, { maxTokens: 256 })
        .then((response) => {
            console.log('Answer:', response.text);
            return speech.speak(response.text);
        })
        .catch((error) => console.error(error.code, error.message));
});
```

******

### Activation vocale

******

Activez "Écoute permanente" (désactivée par défaut) sous "Activation vocale" dans Paramètres > Voix, puis dites un mot d'activation suivi d'une phrase pour poser une question. L'enregistrement et la reconnaissance se font tous deux hors ligne sur le téléphone, dans 3-Macaw Speech; 3-Stone AI ne demande pas l'autorisation du micro. Les mots d'activation se saisissent un par ligne, 5 au maximum, par défaut "小石小石" et "Hey Stone"; le chinois est reconnu par son pinyin, et les mots anglais doivent figurer dans le dictionnaire du modèle de reconnaissance. La sensibilité a trois niveaux: "Élevée" se déclenche plus facilement, "Faible" donne moins de fausses activations. La durée d'écoute peut être de 10, 30 ou 60 minutes, après quoi elle se désactive, ou "Toujours active" (par défaut); si une conversation est encore en cours à l'échéance, elle se désactive à la fin de ce tour. Avec "Écouter uniquement pendant la charge", elle se met en pause quand vous débranchez le téléphone et reprend quand vous le rebranchez. Après le mot d'activation, si le téléphone est déverrouillé et que 3-Stone AI est à l'écran ou autorisé à "afficher par-dessus d'autres applications" (nécessaire à partir d'Android 10; la question vous est posée une fois quand vous activez l'interrupteur), la discussion s'ouvre: ce que vous dites s'affiche en gris dans le champ de saisie, est envoyé quand vous avez fini, puis une conversation vocale suit (l'écoute reprend après la lecture de la réponse); un brouillon ou des pièces jointes déjà présents dans le champ de saisie sont conservés. Sinon (écran verrouillé ou éteint, ou pas d'autorisation), aucun écran ne s'ouvre: la question est envoyée et la réponse lue à voix haute en arrière-plan, puis l'attente du mot d'activation reprend; ouvrir la discussion à ce moment-là lui confie ce tour. Dire le mot d'activation dans les 5 minutes qui suivent un tour poursuit la même conversation; au-delà de 5 minutes, une nouvelle conversation commence. Les conversations lancées par le mot d'activation utilisent le modèle sélectionné dans la discussion et le même historique que la saisie au clavier, et ne passent jamais d'elles-mêmes à un autre modèle.

- **De quoi l'écoute permanente a-t-elle besoin?** De 3-Macaw Speech 1.6.0 ou version ultérieure, avec son modèle de mot d'activation et son modèle de reconnaissance téléchargés et l'autorisation du micro accordée; AutoJs6 doit aussi être installé sur le téléphone. La page des paramètres indique ce qui manque et propose un moyen d'y remédier. Une seule des applications 3-Stone AI, 3-Stove Agent et 3-Macaw Speech peut écouter en permanence à la fois: si une autre est déjà active, la page des paramètres le signale et propose un bouton comme "Ouvrir les paramètres de 3-Stove Agent" pour la désactiver d'abord là-bas.
- **Que vois-je pendant qu'elle est active, et combien de batterie consomme-t-elle?** Le voyant du micro reste allumé (3-Macaw Speech enregistre en continu), et 3-Stone AI et 3-Macaw Speech affichent chacune une notification permanente. Celle de 3-Stone AI indique l'état en cours (en attente du mot d'activation, écoute, réflexion, lecture de la réponse, en pause): pendant l'attente vous pouvez "Désactiver" l'écoute permanente, pendant une conversation vous pouvez "Arrêter" le tour, et "Ouvrir" ouvre toujours la discussion; quand une question n'a pas été envoyée ou qu'une réponse a échoué, elle en donne la raison. La notification ne contient jamais ce que vous avez dit ni la réponse, et sur un écran de verrouillage qui masque les contenus sensibles elle n'affiche que l'état. Mesuré sur 30 minutes écran éteint, les statistiques de batterie de chaque téléphone ont estimé: Sony XQ-AT72 environ 17 mAh, Sony XQ-DQ72 environ 18 mAh, OnePlus OPD2413 environ 33 mAh, presque entièrement imputés à 3-Macaw Speech (surtout l'enregistrement) et moins de 0,01 mAh à 3-Stone AI elle-même; chaque téléphone fait son estimation à sa façon, les chiffres ne sont donc pas comparables entre eux. Pour économiser la batterie, réglez une durée d'écoute ou activez "Écouter uniquement pendant la charge".
- **Répond-elle quand le téléphone est verrouillé?** Oui. Quand elle entend le mot d'activation écran verrouillé ou éteint, elle envoie la question et lit la réponse à voix haute en arrière-plan sans déverrouiller; les personnes autour de vous peuvent donc aussi lui poser des questions avec le mot d'activation, et avec un service en ligne la consommation est imputée à votre compte. Si vous ne le souhaitez pas, désactivez l'écoute permanente avant de laisser le téléphone, ou réglez une durée d'écoute.
- **Comment interrompre une réponse en cours de lecture?** Redire le mot d'activation pendant l'attente ou la lecture d'une réponse arrête ce tour et écoute aussitôt la phrase suivante. Vous pouvez interrompre la lecture d'une réponse en disant le mot d'activation, mais le téléphone diffuse lui-même le son par son haut-parleur, si bien qu'il faut parfois le répéter une ou deux fois; vous pouvez aussi toucher "Arrêter" dans la notification ou dans la barre d'état. Une réponse qui contient le mot d'activation ne s'interrompt pas elle-même.
- **Pourquoi n'entend-elle parfois pas le mot d'activation?** Pendant un appel ou quand une autre application enregistre, le système leur donne le micro en priorité, elle ne peut donc pas entendre le mot d'activation; elle reprend d'elle-même quand l'autre application cesse d'enregistrer. Pendant que vous dictez dans la discussion, que vous utilisez la fenêtre de reconnaissance, l'assistant numérique ou le service de reconnaissance de 3-Macaw Speech, ou qu'un script appelle `speech.listen`, l'écoute permanente se met d'elle-même en pause, la notification indique "En pause", et elle reprend ensuite sans rien faire. Si vous maintenez le bouton marche pendant qu'elle écoute votre question après le mot d'activation, l'assistant numérique indique "Le microphone est occupé"; terminez la phrase et réessayez.
- **Que faire après un redémarrage ou une mise à jour?** Après le démarrage du téléphone ou la mise à jour de l'application, 3-Stone AI ne commence pas à enregistrer d'elle-même mais affiche une notification "Écoute permanente en pause"; touchez-la ou ouvrez 3-Stone AI une fois pour reprendre. Si le système arrête 3-Stone AI en arrière-plan pendant l'écoute (par exemple pour libérer de la mémoire), la même notification apparaît; certains systèmes (ColorOS, par exemple) n'en affichent pas, et la prochaine ouverture de 3-Stone AI reprend l'écoute et le signale une fois. Android 14 et versions ultérieures ne permettent pas aux applications de rouvrir le micro en arrière-plan; avec "Écouter uniquement pendant la charge", il peut donc falloir toucher la notification quand vous rebranchez le téléphone.
- **L'écoute permanente s'arrête toute seule sous ColorOS ou HyperOS (MIUI)?** Ces systèmes arrêtent les applications en arrière-plan. Dans les paramètres du système, autorisez 3-Stone AI et 3-Macaw Speech à démarrer automatiquement et réglez leur utilisation de la batterie sur sans restriction (par exemple "Démarrage automatique" sous ColorOS, "Démarrage automatique" et l'économiseur de batterie "Aucune restriction" sous HyperOS). Quand le système restreint l'activité en arrière-plan de 3-Stone AI, la page des paramètres affiche un avis "Autoriser l'activité en arrière-plan".
- **Pourquoi la première réponse après l'activation est-elle plus lente?** Tant que l'écoute permanente est active, un modèle local utilisé dans la discussion est libéré de la mémoire après 5 minutes d'inactivité et rechargé à l'activation suivante; lors des essais, la première phrase de la réponse est alors arrivée environ 0,6 - 0,9 s plus tard. La première fois après un redémarrage ou l'arrêt du processus, il a fallu environ 2,3 - 4,2 s entre la fin de la question et la lecture de la première phrase. Les modèles en ligne ne sont pas concernés.
- **Pas de réponse écran éteint ou verrouillé?** Une conversation en arrière-plan écran éteint ou verrouillé avec un modèle local occupant environ 4 Go de mémoire, comme Gemma 4 E4B, peut être arrêtée par le système faute de mémoire (mesuré sur un Sony XQ-DQ72, arrêtée après quelque 13 secondes de réflexion). Une notification "Écoute permanente en pause" apparaît alors; touchez-la pour reprendre (les systèmes qui ne l'affichent pas, comme ColorOS, reprennent l'écoute et le signalent une fois à la prochaine ouverture). Pour cet usage, passez à E2B (environ 2 Go) ou à un service en ligne.
- **Écran éteint, la réponse d'un service en ligne s'arrête plusieurs minutes en cours de lecture?** Quelques minutes après l'extinction de l'écran, le téléphone passe en économie d'énergie profonde (Doze), et certains systèmes coupent alors le réseau des applications en arrière-plan, même avec la notification de l'écoute permanente affichée. Plus aucun texte de la réponse du service en ligne n'arrive: la lecture s'arrête là et ne reprend que quand l'écran se rallume, que le téléphone est branché ou que le système laisse brièvement passer le réseau (mesuré sur un OnePlus OPD2413 sous ColorOS 15: question posée après 4 minutes écran éteint, un essai n'a reçu aucun texte en 10 minutes, un autre a fini en 18 secondes; lors d'un test manuel, deux passages étaient espacés d'environ 5 minutes). Ce n'est pas un problème de lecture; les modèles locaux n'utilisent pas le réseau et ne sont pas concernés. Pour de longues conversations écran éteint, essayez de régler l'utilisation de la batterie de 3-Stone AI sur sans restriction comme dans le point ColorOS ci-dessus, ou utilisez un modèle local.
- **J'ai posé une question mais elle n'a pas été envoyée?** Tant qu'une autre réponse est encore en cours de génération, ou si le modèle sélectionné n'est pas disponible, la phrase n'est pas envoyée: la discussion la garde dans le champ de saisie et en indique la raison, et en arrière-plan c'est la notification qui l'explique.

******

### Formats du modèle et des données

******

Formats de modèles et entrées pris en charge:

```text
model package: .litertlm
input: text/plain history + application/json schema; negotiated 2.1: image/jpeg and image/png descriptors
output: streamed text/plain or application/json text chunks
runtime: LiteRT-LM 0.15.0
```

******

### Interface du plugin

******

L'hôte découvre et appelle le plugin avec les identités suivantes:

```text
service action: org.autojs.plugin.AI_PROVIDER
plugin id: three-stone-ai
protocol provider id: autojs6.three-stone-ai
engine: three-stone-ai
variant: default
protocol: V2 (2.0 / 2.1)
required host build: 5276
```

AI Provider V2 expose un catalogue paginé unique de cibles `local:*` et `profile:*`. Chaque cible déclare séparément son provider, son modèle, sa localité, sa configuration et sa disponibilité, ses capacités, ses limites, ses contrôles et ses origines HTTPS. Un catalogue uniquement local déclare ON_DEVICE/NONE; la présence de profils en ligne déclare HYBRID/PLUGIN_MANAGED et l'union exacte de leurs origines HTTPS. Le profil backend local reste un contrôle facultatif de la cible, et aucune cible ni aucun profil indisponible ne fait l'objet d'un repli silencieux.

La build hôte 5276 ou ultérieure et Android 7.0 ou ultérieur sont requis. Les builds produisent les APK armeabi-v7a, arm64-v8a, x86, x86_64, universal. Sur x86 et armeabi-v7a, utilisez l'APK individuel correspondant pour l'application, l'IA en ligne et l'intégration hôte. L'inférence locale LiteRT-LM nécessite arm64-v8a ou x86_64 et la bibliothèque native correspondante dans l'APK. L'APK universal contient uniquement des bibliothèques 64 bits et ne peut pas être installé sur un appareil exclusivement 32 bits.

******

### État de l'intégration hôte

******

> Dans AutoJs6 (build 5276 et suivants), `ai.catalog()` renvoie chaque modèle local importé et profile en ligne configuré dans un catalogue de cibles unique, avec ID exact, fournisseur, modèle, localité, configuration, disponibilité, capacités, contrôles, limites, origine et profiles backend locaux. Passez un `target` exact à `ai.ask`, `ai.chat`, `ai.stream` ou `ai.session` ; `target` seul sélectionne le plugin officiel 3-Stone AI, tandis que `plugin: true` utilise sa cible par défaut déclarée. Les cibles locales peuvent proposer `cpu`, `gpu` et `npu` indisponible ; les cibles en ligne n'ont aucun profile d'exécution local. Un backend ou une cible indisponible échoue sans repli et les routes locale/en ligne ne changent jamais automatiquement. Les réponses terminées et diffusées exposent target, plugin, profile, raisonnement, motif de fin, usage complet et durée mesurée par le fournisseur. Des erreurs stables distinguent fournisseur absent ou désactivé, cible inconnue, non configurée, indisponible ou aux capacités incompatibles et backend indisponible. `responseSchema` active la sortie structurée ; `structuredJson: true` sans schema utilise une racine object par défaut et les sessions persistantes fixent le même target, schema et backend facultatif pour tous les tours.

Les applications signées séparément demandent un accès IA explicite dans le module, lié à leur identité et installation; la révocation dans les réglages arrête les requêtes actives. Cette autorisation couvre les modèles locaux et les comptes en ligne enregistrés. Les appels en ligne peuvent consommer un quota payant. Utilisez ai.hasAccess() et ai.requestAccess() dans Node.js, Bun ou Workers.

******

### Sécurité et confidentialité

******

Le plugin demande `INTERNET` pour les téléchargements de modèles recommandés déclenchés par l'utilisateur, les requêtes vers une cible en ligne configurée et les mises à jour du catalogue public de modèles prédéfinis depuis GitHub sur la page "Modèles et services". Ces mises à jour ne nécessitent aucune clé API, ne lancent aucune inférence et ne démarrent ni à l'activation du plugin ni pendant la génération locale. Les identifiants restent dans le stockage privé chiffré du plugin et ne traversent jamais Binder ni le catalogue de cibles. Le plugin ne demande aucune permission générale de stockage. Les téléchargements de fichiers de modèles utilisent des révisions HTTPS immuables, une taille et un SHA-256 épinglés, et n'écrivent que dans un fichier partiel du stockage privé `files/model-downloads` (nouvelles tentatives automatiques et reprise après une interruption); le modèle n'est déplacé dans `files/models` et confié à l'import pour une activation atomique qu'après la réussite de l'en-tête LiteRT-LM, de la taille, de l'empreinte, du flush et du fsync. Le service Provider original de l'hôte vérifie aussi le paquet AutoJs6, l'UID appelant et les signatures. Les fonctions vocales ne demandent pas l'autorisation du micro: c'est l'application de reconnaissance ou 3-Macaw Speech qui enregistre. La dictée en direct et la conversation vocale sans écran de reconnaissance se lient directement au service vocal de 3-Macaw Speech (`org.autojs.plugin.SPEECH`, que seules les applications disposant de l'autorisation de plugin d'AutoJs6 peuvent lier); 3-Stone AI ne reçoit que le texte reconnu, jamais l'audio. Le texte reconnu et le texte lu ne sont pas journalisés, et les messages dictés sont enregistrés comme les messages saisis. Le raisonnement renvoyé par un modèle est enregistré uniquement dans l'historique local des conversations; il n'est pas renvoyé au service en ligne lors des tours suivants, et les scripts ne le reçoivent pas via l'interface du plugin. Les pièces jointes de la discussion sont lues par les sélecteurs du système, sans autorisation de stockage ni de photos; les fichiers choisis sont copiés dans `files/attachments`, privé à l'application, envoyés uniquement au service du modèle en ligne choisi et supprimés avec la conversation. Ouvrir une pièce jointe dans une autre application accorde un accès en lecture temporaire via un FileProvider qui n'expose que `files/attachments`. Une image longue partagée est écrite dans le cache de l'application `cache/share` et transmise à la feuille de partage par un FileProvider distinct qui n'expose que ce répertoire; avant chaque nouvelle image, les images de plus de 24 heures sont supprimées et 3 au plus sont conservées. Le Markdown exporté n'est écrit qu'à l'emplacement que vous choisissez dans la boîte d'enregistrement du système. Parmi les en-têtes de requête personnalisés d'un service, les valeurs secrètes sont stockées chiffrées sur l'appareil via Android Keystore, comme la clé API; elles ne sont jamais réaffichées dans l'interface ni incluses dans les exports, et doivent être saisies de nouveau après un import, un clonage ou un changement de fournisseur ou de source HTTPS. Les clés API et valeurs secrètes qui apparaissent dans les détails d'erreur du fournisseur sont remplacées par `[redacted]`. Les valeurs fixes sont stockées en clair et incluses dans les exports: ne saisissez pas de clé comme valeur fixe. L'activation vocale ajoute 5 autorisations: `FOREGROUND_SERVICE` et `FOREGROUND_SERVICE_SPECIAL_USE` (l'écoute permanente fonctionne comme service de premier plan tant qu'elle est active), `POST_NOTIFICATIONS` (la notification permanente; demandée quand vous activez l'interrupteur, à partir d'Android 13), `SYSTEM_ALERT_WINDOW` (facultative, pour ouvrir la discussion par-dessus d'autres applications après le mot d'activation; demandée une fois quand vous activez l'interrupteur) et `RECEIVE_BOOT_COMPLETED` (après le démarrage du téléphone, elle affiche seulement le rappel pour reprendre, sans jamais commencer à enregistrer); l'autorisation du micro n'est toujours pas demandée. Deux composants sont désormais exportés, uniquement vers les applications qui détiennent l'autorisation de plugin AutoJs6 (`org.autojs.permission.PLUGIN`): `.speech.ResidentListenerService`, désactivé par défaut et activé seulement pendant l'écoute permanente, permet à 3-Stove Agent et à 3-Macaw Speech de savoir qui écoute; `.speech.ResidentListenerSettings` leur permet d'ouvrir les paramètres vocaux de cette application. Le récepteur qui affiche le rappel pour reprendre n'est pas exporté. Ce qui est entendu après le mot d'activation et les réponses ne sont pas écrits dans les journaux et n'apparaissent jamais dans les notifications.

******

### Limites opérationnelles

******

- Une importation de modèle est limitée à 8 GiB et doit laisser au moins 256 MiB libres.
- Un seul téléchargement de modèle inachevé est conservé; lancer celui d'un autre modèle l'abandonne (la confirmation le précise). La bibliothèque de téléchargement commune aux plugins officiels d'AutoJs6 écrit le téléchargement dans le stockage privé `files/model-downloads/<sha256>/model.litertlm.part`: après une coupure réseau, elle réessaie automatiquement deux fois (après environ 2 puis 5 secondes), chaque fois en reprenant par une requête HTTP Range; une pause, la fermeture de l'application ou l'arrêt du processus conservent ce fichier, et la reprise ou une nouvelle tentative revérifie d'abord la partie reçue avant de continuer; une annulation, un contenu invalide ou une empreinte non conforme le suppriment. Un téléchargement inachevé n'est jamais supprimé en raison de son âge. Un fichier vérifié est déplacé vers `files/models/.download-<sha256>.part` puis confié à l'import. Au démarrage à froid, le téléchargement le plus récent d'un modèle recommandé non encore importé est restauré en pause et les autres sont supprimés; un fichier inachevé laissé par la 1.7.0 dans `files/models/.download-<sha256>.part` est déplacé au nouvel emplacement et reprend à partir des octets déjà reçus.
- Les modèles locaux téléchargés et importés sont stockés dans les données privées de l'application (`files/models`), et l'espace qu'ils occupent est indiqué sur les cartes de la section "Modèles locaux" et dans le panneau de changement de modèle. Désinstaller le plugin ou effacer ses données supprime aussi ces modèles; les fichiers de modèle téléchargés auparavant ailleurs peuvent être ajoutés avec "Importer un fichier de modèle".
- Un coordinateur d'import unique à portée application maintient le travail pendant la recréation de Activity. Un pending journal synchronisé par fsync permet la récupération au démarrage à froid et le nettoyage des fichiers temporaires stale `.incoming`, `.current` et `.pending`. La récupération supprime uniquement une destination créée par la tentative actuelle et jamais publiée par current metadata; les générations publiées, current et historiques nommées par hash sont conservées.
- Pour éviter les conditions de concurrence interprocessus avec le processus isolé `:provider`, les imports ne suppriment pas automatiquement les générations précédentes nommées par hash SHA-256. La section "Modèles locaux" permet de supprimer des modèles du catalogue et de récupérer les fichiers nommés par hash qui ne sont plus référencés.
- Une seule session de génération peut être active dans le processus. Les descripteurs sont dupliqués avant le travail asynchrone et fermés selon les quotas du protocole.
- Le provider conserve au plus un Engine initialisé, indexé par le SHA-256 du modèle et le profil backend. Les requêtes avec la même paire le réutilisent; un changement de clé, cinq minutes d'inactivité ou une pression mémoire explicite le libèrent en toute sécurité.
- La vérification d'un modèle prouve uniquement que `Engine.initialize()` réussit sur l'appareil et le runtime inclus actuels; elle n'évalue pas la qualité de sortie et peut être relancée après un changement d'appareil ou de runtime.
- Le provider annonce un plafond de contexte de 256 KiB et un plafond de sortie de 64 KiB. Les requêtes et modèles peuvent imposer des limites inférieures.
- Le schema de réponse doit être un objet JSON de 64 KiB au maximum. Les mots-clés acceptés sont ceux implémentés par le runtime LiteRT-LM/LLGuidance intégré; la sortie complète est analysée et validée strictement, il faut donc réserver assez de `maxTokens` pour la valeur JSON entière.
- `maxTokens` accepte les entiers de 1 à 2 147 483 647. S'il est omis, le nombre de tokens de sortie est laissé au modèle ou au moteur; la limite de sécurité de sortie de 64 KiB du fournisseur reste applicable. `temperature` doit être fini et positif ou nul, `topK` un entier positif et `topP` fini entre 0 et 1. Omettre les trois réglages d'échantillonnage conserve les valeurs du modèle ou moteur ; un remplacement partiel complète les réglages omis avec la base LiteRT-LM `topK: 1`, `topP: 0.95` et `temperature: 1`.
- Le streaming utilise des credits finis et des chunks bornés pour éviter les tampons illimités ou les callbacks sans contre-pression.
- Les tokens de usage proviennent directement des compteurs de cache KV et decode de Conversation dans LiteRT-LM, sans estimation par caractères. `durationMillis` mesure uniquement la génération du plugin et exclut la découverte, la liaison, la liste des modèles et la distribution de l'hôte.
- Une `ai.session` persistante autorise un seul tour actif et conserve sa Conversation native après une fin normale; elle doit être recréée après une annulation, un timeout, un échec de génération ou une fermeture explicite.
- L'annulation, la fermeture de session et le timeout arrêtent la publication et terminent la requête avec un seul état terminal.
- Dans Paramètres > Modèles et services, ouvrez les "Détails du service" et activez "Entrée d'images" depuis le menu de ligne de chaque modèle de la liste qui accepte les images. Elle est désactivée par défaut pour les services existants. Les images sont envoyées uniquement à ce service. LiteRT et ai.session persistant restent textuels; les captures Agent nécessitent Android 11+, des versions compatibles de AutoJs6 et AI Agent, le groupe observe et l'entrée d'images activée pour le modèle exact sélectionné.
- Limites des pièces jointes: 5 Mo par image, 256 Ko par fichier texte, qui doit être en UTF-8 valide, 32 Mo et 100 pages au plus par PDF (les PDF chiffrés sont refusés), 20 par message et 48 Mo au total par conversation. Octets bruts de pièces jointes par requête: 32 Mo pour Anthropic et les services compatibles OpenAI, 20 Mo pour Gemini; les services compatibles OpenAI n'acceptent pas les PDF. Un message qui dépasse la limite de la cible choisie n'est pas envoyé, et la limite est indiquée.
- Chaque échange garde au plus 8 versions; quand les versions masquées d'une conversation dépassent environ 2 MiB au total, les plus anciennes partent en premier. Supprimer un message qui a plusieurs versions ne supprime que la version affichée.
- Une image longue de plus de 16384 pixels de haut est réduite proportionnellement; en cas de mémoire insuffisante, l'échelle est divisée par deux et l'opération réessayée, puis, en cas de nouvel échec, il vous est proposé d'exporter en Markdown. Une conversation dont la réponse est encore en cours de génération ne peut pas être exportée.
- AiGoCode gpt-5.6-sol a réussi les tests réels avec image initiale et image dans un résultat d'outil sur Provider 1.2.0 / build 218. Ces images synthétiques ne prouvent ni la compatibilité des autres cibles ni la réussite d'une tâche visuelle Agent complète.
- Les échecs en ligne exposent uniquement des catégories fixes `ONLINE_*` dans le champ facultatif `providerCode`. Les exceptions inconnues restent sans catégorie; les URL, identifiants, réponses du service et textes originaux des exceptions sont exclus. Le code d'échec et la politique de nouvelle tentative restent inchangés.
- Chaque service compte au plus 16 en-têtes de requête personnalisés: les noms font 1 - 64 octets de caractères token RFC 9110 et sont uniques sans tenir compte de la casse; les valeurs fixes et secrètes font 1 - 1024 octets de caractères ASCII visibles et d'espaces; l'ensemble des en-têtes de requête fait au plus 8192 octets (chaque entrée "Générée par conversation" compte pour 36 octets). Les 22 en-têtes envoyés par le plugin ou gérés par la connexion HTTP ne sont pas personnalisables et sont aussi refusés à l'import. Un en-tête secret dont la valeur n'a jamais été définie n'est pas envoyé; si un enregistrement de valeur secrète ne peut pas être lu, toute la requête échoue au lieu d'être envoyée sans l'en-tête.

******

### Capacités non déclarées

******

- L'interface du plugin ne déclare pas la sortie reasoning, donc les scripts ne reçoivent pas le raisonnement (il n'est affiché que dans la discussion du lanceur). Les cibles LiteRT-LM locales ne déclarent toujours pas tools.
- Les outils natifs autorisent 16 tours et 32 appels en attente au maximum. Les résultats doivent correspondre exactement au lot attendu; limites de contexte/sortie, annulation et délai initial restent actifs. Les outils natifs ne se combinent pas avec les tours persistants ai.session; l'historique initial refuse le rôle tool.
- Le téléchargement de fichiers de modèles depuis une URL arbitraire n'est pas pris en charge. Les modèles prédéfinis peuvent être actualisés depuis le catalogue public du projet, sans créer de services ni vérifier les droits du compte. Le catalogue de cibles ne présente que les modèles locaux importés et les services en ligne explicitement configurés; les téléchargements locaux restent limités aux recommandations intégrées et épinglées.
- L'inférence NPU n'est pas déclarée: le profil reste visible comme `unavailable` avec `npu-runtime-not-packaged`. GPU n'est déclaré que si `libOpenCL.so` est chargeable, et l'extension `.litertlm` ne garantit toujours pas l'initialisation du modèle.

******

### Feuille de route

******

La feuille de route est organisée en fonctionnalités livrables, chacune vérifiable séparément

- [Consulter ROADMAP.md](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/ROADMAP.md)

******

### Historique des versions

******

# v1.10.0

###### 2026/12/04

* `Note` L'activation vocale nécessite 3-Macaw Speech 1.6.0 ou version ultérieure, et une seule des applications 3-Stone AI, 3-Stove Agent et 3-Macaw Speech peut écouter en permanence à la fois. Tant qu'elle est active, le voyant du micro reste allumé, les deux applications affichent une notification permanente et la batterie se décharge plus vite. Elle répond aussi au mot d'activation quand le téléphone est verrouillé, donc les personnes autour de vous peuvent aussi poser des questions; désactivez l'écoute permanente avant de laisser le téléphone si vous ne le souhaitez pas
* `Note` L'activation vocale ajoute 5 autorisations: service de premier plan (deux), notifications (demandée quand vous activez l'interrupteur, à partir d'Android 13), affichage par-dessus d'autres applications (facultative) et un rappel après le démarrage du téléphone; l'autorisation du micro n'est toujours pas demandée. Des systèmes comme ColorOS et HyperOS peuvent arrêter les applications en arrière-plan: autorisez 3-Stone AI et 3-Macaw Speech à démarrer automatiquement et réglez leur utilisation de la batterie sur sans restriction
* `Fonctionnalité` Ajout de l'activation vocale: activez "Écoute permanente" dans Paramètres > Voix, puis dites un mot d'activation (par défaut "小石小石" et "Hey Stone", jusqu'à 5) suivi de votre question, sans ouvrir l'application d'abord. Téléphone déverrouillé, la discussion s'ouvre, ce que vous dites s'affiche en gris dans le champ de saisie, est envoyé quand vous avez fini et une conversation vocale suit, et un brouillon ou des pièces jointes déjà présents sont conservés; écran verrouillé ou éteint, ou sans l'autorisation d'afficher par-dessus d'autres applications, la question est envoyée et la réponse lue à voix haute en arrière-plan, et vous la retrouvez ensuite dans la discussion. Une nouvelle activation dans les 5 minutes qui suivent un tour poursuit la même conversation
* `Fonctionnalité` Dire le mot d'activation pendant l'attente ou la lecture d'une réponse l'interrompt et écoute aussitôt la phrase suivante (le téléphone diffuse lui-même le son, il faut donc parfois le répéter une ou deux fois pendant la lecture; vous pouvez aussi toucher "Arrêter" dans la notification ou la barre d'état); une réponse qui contient le mot d'activation ne s'interrompt pas elle-même
* `Fonctionnalité` Vous pouvez régler la durée d'écoute (10, 30 ou 60 minutes, ou toujours active; si une conversation est encore en cours à l'échéance, ce tour se termine d'abord), l'écoute uniquement pendant la charge, les mots d'activation et la sensibilité (élevée, moyenne, faible)
* `Fonctionnalité` La notification permanente indique "En attente du mot d'activation", "Écoute en cours", "Réflexion en cours", "Lecture de la réponse" ou "En pause", et permet d'"Arrêter" le tour ou d'"Ouvrir" la discussion; quand une question n'a pas été envoyée ou qu'une réponse a échoué, elle en donne la raison. Elle ne contient jamais ce que vous avez dit ni la réponse, et sur un écran de verrouillage qui masque les contenus sensibles elle n'affiche que l'état
* `Fonctionnalité` L'écoute permanente cohabite avec les autres usages du micro de 3-Macaw Speech: pendant que vous dictez dans la discussion ou utilisez sa fenêtre de reconnaissance, son assistant numérique ou son service de reconnaissance, elle se met en pause et reprend ensuite d'elle-même. Après un redémarrage ou une mise à jour, et quand le système arrête 3-Stone AI en arrière-plan pendant l'écoute (par exemple faute de mémoire quand un modèle local d'environ 4 Go comme Gemma 4 E4B répond écran éteint), une notification "Écoute permanente en pause" apparaît; touchez-la ou ouvrez l'application une fois pour reprendre, elle ne commence jamais à enregistrer d'elle-même
* `Correctif` Sur les systèmes qui gèlent les applications en arrière-plan, comme HyperOS, une phrase envoyée depuis l'assistant numérique de 3-Macaw Speech n'était parfois ni affichée ni envoyée: la discussion attendait toujours qu'AutoJs6, gelé, réponde avec ses réglages d'apparence. Désormais elle attend au plus 1 seconde, puis continue avec l'apparence mémorisée en dernier
* `Correctif` Lorsque le plugin suit AutoJs6 et que le mode nuit d'AutoJs6 est réglé pour suivre le système, le premier démarrage à froid après un passage du système entre clair et sombre affichait encore l'écran de démarrage dans l'ancien mode, puis basculait vers la bonne apparence. L'écran de démarrage change désormais avec le système (Android 12 et versions ultérieures)
* `Amélioration` Avec l'écoute permanente active, 3-Stone AI reste en marche en arrière-plan; un modèle local utilisé dans la discussion (Gemma 4 E2B occupe par exemple environ 1,5 Go) et le moteur de lecture sont donc désormais libérés de la mémoire après 5 minutes d'inactivité et rechargés au besoin; la première phrase de la réponse suivante arrive environ 0,6 - 0,9 s plus tard. Les modèles en ligne ne sont pas concernés
* `Amélioration` La langue de lecture suit désormais la réponse elle-même: sa première phrase décide, si bien qu'avec une interface en anglais une réponse en chinois est lue avec une voix chinoise, et de même pour les réponses en japonais, coréen, russe et arabe; l'anglais et les autres textes en alphabet latin sont lus avec une voix anglaise quand la langue de l'application ne s'écrit pas en alphabet latin (comme le chinois ou le japonais; le téléphone doit avoir une voix anglaise ou chinois-anglais), et toujours dans la langue de l'application quand elle s'écrit en alphabet latin (comme le français). Cela vaut pour la lecture automatique dans la discussion, les réponses après un mot d'activation et "Lire à voix haute" sur une réponse
* `Amélioration` Remplacement des liens vers autojs6.com par leurs adresses GitHub (ce domaine expire en mars 2027)

# v1.9.0

###### 2026/11/30

* `Fonctionnalité` Si 3-Macaw Speech est installé, toucher le micro dicte en direct dans le champ de saisie au lieu d'ouvrir un écran de reconnaissance: le texte pas encore définitif est en gris, chaque phrase devient définitive après une pause et l'écoute continue, vous pouvez donc dire plusieurs phrases d'affilée; la dictée s'arrête quand vous touchez de nouveau le micro (c'est alors un bouton d'arrêt), après 15 secondes sans parole ou au bout de 5 minutes. Quitter la discussion, envoyer ou changer de conversation arrête la dictée, et le texte déjà affiché reste dans le champ de saisie
* `Fonctionnalité` Si 3-Macaw Speech est installé, la conversation vocale lancée par un appui long sur le micro n'ouvre plus d'écran de reconnaissance non plus: ce que vous dites s'affiche en gris à la fin du champ de saisie, chaque phrase est envoyée dès que vous la terminez, et l'écoute reprend après la lecture de la réponse; elle s'arrête après 8 secondes sans parole, avec le bouton de sortie de la barre d'état ou quand vous quittez la discussion, et toucher le micro pendant l'écoute envoie aussitôt ce que vous avez dit
* `Correctif` Dans une conversation suivie avec un modèle local (surtout en conversation vocale), le tour suivant s'arrêtait parfois sur "Resource cache already has an active lease": il demandait le modèle avant que le tour précédent l'ait rendu. Le tour suivant attend désormais ce retour (en général moins d'une seconde); si le modèle reste vraiment occupé par une autre tâche plus d'une minute, "Le modèle sur l'appareil est encore utilisé par une autre tâche" s'affiche au lieu de l'erreur interne
* `Correctif` Dans les longues conversations avec un modèle local, les messages plus anciens n'étaient jamais résumés (chaque tentative échouait), si bien que le modèle oubliait plus facilement le début de la conversation; un modèle local résume désormais après 30 secondes de pause dans la conversation et cède la place à un nouveau tour qui commence entre-temps
* `Correctif` Avec un modèle local et "Nombre maximal de tokens en sortie" laissé sur "Illimité" (par défaut), chaque tour ne reprenait que les deux tours précédents, si bien que le modèle oubliait vite ce qui avait été dit plus tôt (par exemple un nom donné au premier tour); un script AutoJs6 qui appelait `ai.session` avec un modèle local sans `maxTokens` échouait dès le premier tour. Avec "Illimité", un quart du contexte du modèle local (1024 tokens) est désormais réservé à la réponse, le reste à la conversation
* `Correctif` Après une discussion avec un modèle local, un script AutoJs6 qui appelait un modèle local (ou l'inverse) faisait charger à la discussion et au service des scripts chacun sa copie du modèle, ce qui doublait la mémoire utilisée (environ 1,5 Go de plus pour Gemma 4 E2B); sur les téléphones à court de mémoire, le système pouvait mettre fin à l'appel du script ("BINDER_DIED"). Avant de charger le modèle, chaque côté demande désormais à l'autre de rendre sa copie inutilisée, si bien que les deux n'en gardent une que lorsqu'ils génèrent une réponse en même temps
* `Correctif` Lorsque l'apparence du plugin diffère de celle du système (par exemple un système clair et le plugin qui suit un AutoJs6 sombre), un démarrage à froid affichait d'abord le mode et la langue du système, puis basculait vers ceux du plugin. Le plugin retient désormais la dernière langue, le dernier mode et la dernière couleur de thème d'AutoJs6, si bien que le premier écran d'un démarrage à froid les utilise déjà; sur Android 12 et versions ultérieures, il indique aussi son apparence au système, si bien qu'à partir du deuxième lancement après l'installation l'écran de démarrage l'utilise d'emblée (sur Android 11 et versions antérieures, l'écran de démarrage suit toujours le système)
* `Correctif` La conversation vocale et la dictée en direct dans le champ de saisie affichaient "écoute" avant que le micro ait réellement commencé à enregistrer, si bien que les premiers mots pouvaient être perdus; elles affichent désormais d'abord "préparation du micro", puis "écoute" une fois l'enregistrement commencé
* `Correctif` Ouvrir le clavier alors que la discussion était tout en bas cachait les messages les plus récents, et la discussion ne suivait plus la réponse en cours (en conversation vocale avec le clavier ouvert, cela se produisait à chaque tour, et il fallait fermer le clavier pour voir les messages). Lorsque le clavier s'ouvre ou que le champ de saisie grandit, une discussion tout en bas remonte désormais avec lui et continue de suivre la réponse; une discussion remontée dans son historique ne bouge pas, pas plus qu'avec "Suivre automatiquement la réponse en continu" désactivé
* `Amélioration` Quand le micro est utilisé par une autre application (par exemple l'écoute permanente des versions de 3-Stove Agent antérieures à la 1.5.0) ou que 3-Macaw Speech n'a pas encore de modèle de reconnaissance, cette dictée ou ce tour de conversation ouvre plutôt sa fenêtre de reconnaissance (la fenêtre met en pause l'écoute de l'autre application et vous guide pour télécharger un modèle); sans l'autorisation du micro, l'écran d'autorisation de 3-Macaw Speech s'ouvre. Paramètres > Voix indique si la dictée en direct dans le champ de saisie fonctionne et, sinon, pourquoi. Sans 3-Macaw Speech, ou avec "Privilégier 3-Macaw Speech" désactivé, rien ne change
* `Dépendance` Ajout de l'interface de plugin vocal speech-api d'AutoJs6, contrat v3 (dictée en direct et conversation vocale dans le champ de saisie)

# v1.8.0

###### 2026/11/27

* `Note` Une fois des en-têtes de requête ajoutés à un service, la configuration des services est enregistrée dans un nouveau format (de même pour les exports qui contiennent des en-têtes de requête), que la version 1.7.2 et les versions antérieures ne savent pas lire. Pour revenir à une ancienne version, supprimez d'abord les en-têtes de requête de tous les services et enregistrez
* `Fonctionnalité` Les services en ligne peuvent avoir des en-têtes de requête personnalisés: sur la page "Modèles et services", ouvrez un service et touchez "En-têtes de requête" dans "Connexion" pour en ajouter, en modifier ou en supprimer, jusqu'à 16 par service. Trois sources de valeur sont possibles: une valeur fixe; une valeur secrète (cochez "Secret", coché par défaut lorsque le nom contient auth, key, token ou secret); "Générée par conversation" (identique pendant toute une conversation, même après être passé à un autre modèle du même service). Les services des 6 fournisseurs peuvent les utiliser. Les en-têtes de requête s'appliquent automatiquement avec la configuration du service: les scripts n'ont pas besoin d'être modifiés, et les sessions persistantes des scripts (ai.session) utilisent aussi un identifiant de session fixe
* `Fonctionnalité` Les valeurs secrètes sont stockées chiffrées sur cet appareil; l'interface affiche seulement "Définie", elles ne sont pas réaffichées lors de la modification et ne sont pas incluses dans les exports. Après l'import ou le clonage d'un service, les valeurs secrètes sont "Non définie" et la carte du service indique "Valeur d'en-tête requise"; l'en-tête n'est pas envoyé tant que la valeur n'a pas été saisie de nouveau. Lorsque vous changez de fournisseur ou de source HTTPS puis enregistrez, les valeurs secrètes enregistrées sont effacées en même temps que la clé API. Si une clé API ou une valeur secrète apparaît dans les détails d'erreur renvoyés par le fournisseur, elle est remplacée par [redacted]
* `Fonctionnalité` Les en-têtes envoyés par le plugin lui-même (par exemple Authorization, x-api-key, Content-Type) et ceux gérés par la connexion HTTP (par exemple Host, Content-Length) ne sont pas personnalisables, et la boîte de dialogue en indique la raison; User-Agent est personnalisable (il remplace la valeur par défaut du plugin), et anthropic-beta est fusionné avec la valeur que le plugin calcule pour la requête. Lorsque le format ou la longueur d'un nom ou d'une valeur ne convient pas, ou que l'ensemble des en-têtes de requête dépasse 8192 octets, la boîte de dialogue en indique aussi la raison
* `Fonctionnalité` Lors de l'ajout d'un en-tête de requête, vous pouvez déplier "Préréglages courants": choisir Session OpenCode Go ou Attribution OpenRouter ajoute les en-têtes correspondants, et choisir Helicone ou Cloudflare AI Gateway remplit le nom, il ne reste qu'à saisir la clé. Lorsque l'adresse du service est sur opencode.ai mais que l'en-tête de session x-opencode-session manque, la page de détails du service affiche une indication et un bouton "Ajouter"; si un test de connexion ou une discussion reçoit une erreur MissingSessionID, le message d'erreur en explique la cause et propose un bouton "Ajouter l'en-tête de session" pour y remédier
* `Correctif` Lorsque la langue du plugin et celle du système s'écrivent dans des sens opposés (par exemple le plugin passé en arabe sur un système en chinois), les boutons en bas des boîtes de dialogue, comme "Annuler" et "OK", sont désormais inversés avec le reste de l'interface au lieu de rester du côté de la langue du système

##### Autres versions

* [CHANGELOG-fr.md](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/app/src/main/assets/doc/CHANGELOG-fr.md)

******

### Build

******

```powershell
.\gradlew.bat :app:assembleDebug
```

Build de version:

```powershell
.\gradlew.bat :app:assembleRelease
```

Les paramètres viennent de `version.properties`. Le SDK minimal actuel est 24, le SDK cible est 37 et JDK 21 ou ultérieur est requis.

L'ABI du protocole est fournie par les AAR locaux du dépôt dans `libs`:

```text
common-plugin-api.aar
protocol-wire-api.aar
ai-common-api.aar
ai-provider-api.aar
```

Le runtime utilise LiteRT-LM 0.15.0 depuis Maven. Les builds de version conservent les classes LiteRT-LM et produisent deux APK ABI ainsi qu'un APK universal.

******

### Licence

******

Le code source du projet est sous MPL-2.0. LiteRT-LM et les autres composants tiers conservent leurs licences respectives.

******

### Organisation des ressources

******

```text
.readme/lang_*.json
.changelog/lang_*.json
.python/generate_markdown.py
app/src/main/assets/doc/CHANGELOG-*.md
app/src/main/res/values-*/strings.xml
```

`.python/generate_markdown.py` produit les README et changelogs intégrés en 10 langues à partir des sources JSON. Les chaînes Android restent dans leurs propres dossiers de ressources.

******

### Liens

******

- Documentation AutoJs6: https://supermonster003.github.io/AutoJs6-Documentation
- Projet LiteRT-LM: https://github.com/google-ai-edge/LiteRT-LM


[16 KB page alignment and build verification](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/docs/16kb.md)
