// Looks up the question copied from the screen (maestro.copiedText) in output.answers.
// Sets output.found and, when found, output.letter (right card), output.wrongLetter (the first
// card that is not right), output.cardRegex (the card to tap), output.expected (the score after
// the tap). Throws with the copied text when the question stays unknown or does not change.
(function () {
  var MAX_TRIES = 10;
  // Same rules as tools/make_answers.py: whitespace runs to one space, U+2011 to '-', trimmed.
  function normalise(text) {
    return String(text || '')
      .replace(/\s+/g, ' ')
      .split(String.fromCharCode(0x2011)).join('-')
      .trim();
  }

  var key = normalise(maestro.copiedText);
  var table = output.answers[output.db];
  if (!table) {
    throw new Error('answer.yaml: no answers for database "' + output.db + '"');
  }
  var letter = table[key];
  output.tries = output.tries + 1;

  if (letter && key !== output.lastQuestion) {
    var first = String.fromCharCode(0x0410);   // А
    var second = String.fromCharCode(0x0411);  // Б
    output.found = true;
    output.letter = letter;
    output.wrongLetter = letter === first ? second : first;
    var tap = output.want === 'wrong' ? output.wrongLetter : letter;
    output.cardRegex = '(?s)' + tap + '\\. .*';
    output.expected = output.score + (output.want === 'wrong' ? 0 : 1);
    output.lastQuestion = key;
    output.asked = (output.asked || []).concat([key]);   // flow 13
    return;
  }
  if (output.tries >= MAX_TRIES) {
    if (!letter) {
      throw new Error('Question ' + output.n + ' of ' + output.db +
        ' is not in answers.js (run tools/make_answers.py?). Copied text: "' + key + '"');
    }
    throw new Error('Question ' + output.n + ': after ' + MAX_TRIES +
      ' tries the screen still shows the previous question. Copied text: "' + key + '"');
  }
})();
