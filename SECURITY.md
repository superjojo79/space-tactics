# Politique de sécurité — Space Tactics

## Versions supportées

| Version | Support sécurité |
|---|---|
| 1.2.x (branche `main`) | Oui |
| 1.0.x à 1.1.x | Non (mettre à jour vers 1.2.x) |

Les correctifs de sécurité sont appliqués sur la branche `main` et publiés sous forme de nouvelles versions.

## Modèle de menace

Space Tactics est une application Android hors-ligne :

- elle ne déclare aucune permission Android (ni Internet, ni stockage, ni localisation, ni contacts) ;
- elle n'établit aucune connexion réseau ;
- elle ne collecte, ne transmet et ne partage aucune donnée personnelle ;
- elle stocke uniquement la progression de campagne dans les `SharedPreferences` privées de l'application.

Les principaux risques résiduels sont donc :

1. **Sauvegarde locale corrompue ou altérée** — un fichier de préférences modifié manuellement pourrait contenir des types inattendus, des énumérations inconnues ou des valeurs extrêmes.
2. **Dépendances de build compromises** — une action GitHub Actions ou une dépendance Gradle malveillante pourrait tenter d'exfiltrer le jeton du workflow ou d'altérer l'APK.
3. **APK de debug auto-signé** — l'APK de debug fourni n'est pas destiné à une distribution de production ; son certificat de debug n'offre aucune garantie d'identité.

## Mesures en place

### Confidentialité par conception

- Manifeste minimal : aucune balise `<uses-permission>`.
- `android:allowBackup="false"`, `android:fullBackupContent="false"`, `android:dataExtractionRules` excluant toute sauvegarde.
- `android:usesCleartextTraffic="false"`.
- Aucune bibliothèque publicitaire, analytique ou réseau.
- Aucune journalisation de données sensibles.

### Sauvegarde locale

- Format JSON versionné (`version = 2`) avec migration automatique des sauvegardes v1 (une sauvegarde historique sans faction devient une campagne de l'Arche humaine).
- `CampaignCodec.decode` valide la version (1 ou 2 uniquement), la faction, les classes du roster et les technologies de la faction ; il borne les entiers (index de mission, niveau des modules, ressources, identifiants) et rejette les valeurs invalides en retournant `null`.
- Les technologies étrangères ou inconnues présentes dans une sauvegarde sont filtrées au chargement ; un roster contenant une classe hors de la faction jouée fait rejeter la sauvegarde. Une faction absente ou inconnue en v2 est rejetée.
- Une sauvegarde illisible ou d'une version inconnue (0, 3 ou future) est ignorée sans plantage ; l'utilisateur peut repartir sur une nouvelle campagne.
- Les sauvegardes ne déclenchent aucune exécution de code, requête réseau ou désérialisation polymorphe : seul un parseur JSON strict lit des types primitifs.
- Le fichier de préférences est privé à l'application (mode `MODE_PRIVATE`).

### Chaîne de build et CI

- Wrapper Gradle validé par `gradle/actions/wrapper-validation`.
- Actions GitHub épinglées par SHA de commit, avec permissions minimales (`contents: read`).
- Épinglage par SHA obligatoire au niveau du dépôt ; seules les actions GitHub, les actions d'éditeurs vérifiés et trois exceptions explicitement autorisées (`android-actions/setup-android`, `gradle/actions`, `reactivecircus/android-emulator-runner`) peuvent s'exécuter.
- Jeton `GITHUB_TOKEN` en lecture seule par défaut, sans possibilité d'approuver des pull requests.
- `persist-credentials: false` sur le checkout pour ne pas laisser le jeton dans la configuration Git.
- Aucun secret n'est requis par les workflows.
- CodeQL analyse le code Java/Kotlin avec les requêtes de sécurité étendues (push, pull request et analyse hebdomadaire).
- Dependabot surveille les dépendances Gradle et les actions GitHub ; les alertes de vulnérabilités et les mises à jour de sécurité automatiques sont activées.
- Secret scanning et protection contre les push de secrets (push protection) activés.
- Signalement privé des vulnérabilités activé (bouton **Report a vulnerability**).
- Règle de protection de la branche `main` : suppression et force push interdits pour tous ; statuts CI (compilation et tests, lint, mutation, E2E) et CodeQL requis avant de fusionner une pull request ou de pousser, avec dérogation pour le rôle administrateur du dépôt afin de permettre les poussées directes du mainteneur et des mises à jour de documentation.
- La minification R8 et la réduction des ressources sont activées en release.
- Les tests de mutation, tests unitaires, tests d'intégration, tests E2E et le lint Android s'exécutent en CI.

## Signalement d'une vulnérabilité

Merci de ne pas ouvrir d'issue publique pour une vulnérabilité.

1. Utilisez la fonctionnalité **Report a vulnerability** (Private vulnerability reporting) de l'onglet **Security** du dépôt GitHub.
2. Décrivez le composant concerné, les étapes de reproduction, l'impact estimé et, si possible, une proposition de correctif.
3. Vous recevrez un accusé de réception sous 72 heures ouvrées. Une première évaluation est fournie sous 7 jours ouvrés.
4. Une divulgation coordonnée est organisée après publication du correctif.

## Bonnes pratiques pour les contributeurs

- Ne jamais committer de keystore, mot de passe, jeton ou fichier `local.properties`.
- Ne pas ajouter de permission Android sans justification documentée et revue de sécurité.
- Ne pas ajouter de dépendance réseau ou de traqueur.
- Maintenir la lecture défensive de la sauvegarde et les tests du codec.
- Épingler toute nouvelle action GitHub par SHA de commit.
- Exécuter localement avant toute pull request :

```bash
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug
python scripts/mutation-test.py
./gradlew :app:connectedDebugAndroidTest
```

## Construction d'une version de production

L'APK de debug n'est pas représentatif d'une version publiable. Pour une release :

1. générer un keystore de release hors du dépôt et le conserver dans un coffre-fort ;
2. configurer la signature via des variables d'environnement ou un fichier de propriétés ignoré par Git ;
3. exécuter `./gradlew :app:assembleRelease` avec R8 activé ;
4. vérifier la signature avec `apksigner verify --print-certs` ;
5. publier l'APK ou l'Android App Bundle (`.aab`) signé, jamais les artefacts de debug.
