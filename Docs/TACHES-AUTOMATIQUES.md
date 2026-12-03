# Tâches automatiques quand les minutes GitHub sont épuisées

Les tâches programmées de GitHub Actions ne tournent plus quand les minutes gratuites du dépôt privé sont
épuisées (décembre 2026 : jusqu'au 1er janvier 2027).

| Workflow GitHub | Quand | Si ça s'arrête | Relais |
| --- | --- | --- | --- |
| champions.yml | lundi matin | couronnes de l'accueil et badges Mot d'or figés | Codemagic `couronnes`, planifié lundi 06:15 UTC |
| firebase.yml (schedule) | le 1er du mois | rien : les mots du jour sont publiés 364 jours à l'avance | aucun |
| new-pseudos.yml | chaque matin | déjà désactivé | aucun |

Le tournoi du lundi, le mot du jour et les rappels de notifications ne dépendent d'aucun workflow GitHub.
- Le workflow Codemagic précise `xcode: latest` : sans version Xcode, un build reste en attente sur le compte gratuit.
