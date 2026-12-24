// Defaults for everything the shared steps read from `output`. Run once at the start of a flow.
// answers.js is run before this file and sets output.answers.
output.consent = output.consent || 'form'; // sub/consent.yaml; a flow may have set 'none' or 'maybe'
output.db = '';            // database of the test being answered, e.g. 'class10.db'
output.n = 1;              // number of the question on screen
output.score = 0;          // right answers so far
output.want = 'right';     // 'right' or 'wrong' for sub/answer.yaml
output.hints = 0;          // hints to ask for before answering (0, 1 or 2)
output.wrongAt = [];       // sub/quiz.yaml: question numbers to answer wrong
output.hintAt = [];        // sub/quiz.yaml: question numbers on which to ask one hint
output.lastQuestion = '';  // the question answered last, to notice a page that has not changed yet
output.wrongTexts = [];    // wrong answers given: {question, answer} (answer = tapped card without its letter)
