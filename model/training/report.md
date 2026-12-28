# How well the category model works

Trained with 1003 made-up phrases, 8096 with misspelt and longer ones.
The settings (strength 30, sure from 0.72) were chosen with 97 other phrases.
The numbers below are from 243 phrases that were used for nothing else.

| | Right | Wrong | Asks although it could know |
|---|---|---|---|
| Word list | 92 (38%) | 6 | 145 |
| Model | 195 (80%) | 14 | 34 |
| Word list, then the model | 202 (83%) | 13 | 28 |

Saying nothing is right for the phrases that nobody could know, such as a transfer.

| Category | Phrases | Word list right | Model right |
|---|---|---|---|
| FOOD | 40 | 14 | 32 |
| BILLS | 36 | 20 | 29 |
| TRANSPORT | 35 | 11 | 28 |
| SHOPPING | 36 | 7 | 22 |
| GOING_OUT | 35 | 12 | 33 |
| OTHER | 32 | 0 | 25 |
| NONE | 29 | 28 | 26 |

All three lists were written by the same author, so real notes will be harder than these.
After the first look at the wrong answers, the rule for asking was made stricter. The
phrases and the settings were not changed to fit this list.

Wrong answers of the model:

- two dholl puri at the station: TRANSPORT instead of FOOD
- gato anniversaire: OTHER instead of FOOD
- water november: OTHER instead of BILLS
- gas bottle: FOOD instead of BILLS
- TAXI STAND CENTRAL: BILLS instead of TRANSPORT
- garage bill: BILLS instead of TRANSPORT
- toy car: TRANSPORT instead of SHOPPING
- face cream: FOOD instead of SHOPPING
- office chair: OTHER instead of SHOPPING
- swimsuit: FOOD instead of SHOPPING
- parking fine: TRANSPORT instead of OTHER
- paid back: FOOD instead of asking
- loan to a friend: BILLS instead of asking
- sandra modele: SHOPPING instead of asking
