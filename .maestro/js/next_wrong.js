// flow 05: the next remembered wrong answer. One script, MODE from env (default: next).
//   next:   sets output.questionRegex (a selector for the whole question, regex characters
//           escaped, any whitespace, line breaks too, as \s+), output.wrongQuestion and the expected lines output.expRight / output.expMine;
//           output.k counts from 0.
//   first:  the line copied with index 0 is kept (it must be "Правилен отговор: <right text>").
//   second: the line copied with index 1 ("Твоят отговор: <tapped text>") is compared with the expectation.
(function () {
  var nbsp = String.fromCharCode(0xA0);
  var mode = typeof MODE === 'undefined' ? 'next' : MODE;
  var hyphen = String.fromCharCode(0x2011);
  function pattern(text) {
    return String(text).trim().split(/\s+/).map(function (word) {
      return word.replace(/[.*+?^${}()|[\]\\]/g, '\\$&').split(hyphen).join('-').split('-').join('[-' + hyphen + ']');
    }).join('[\\s' + nbsp + ']+');
  }
  function plain(text) {
    return String(text || '').split(nbsp).join(' ').split(hyphen).join('-').replace(/\s+/g, ' ').trim();
  }

  if (mode === 'first') {
    output.gotRight = String(maestro.copiedText || '');
    return;
  }
  if (mode === 'second') {
    var gotRight = plain(output.gotRight);
    var gotMine = plain(maestro.copiedText);
    if (gotRight !== output.expRight || gotMine !== output.expMine) {
      throw new Error('Wrong answer under "' + output.wrongQuestion + '": expected "' + output.expRight +
        '" and "' + output.expMine + '" but the card shows "' + gotRight + '" and "' + gotMine + '"');
    }
    return;
  }

  var entry = output.wrongTexts[output.k];
  if (!entry) {
    throw new Error('No remembered wrong answer number ' + (output.k + 1));
  }
  output.questionRegex = '(?s)\\s*' + pattern(entry.question) + '.*';
  output.wrongQuestion = entry.question;
  output.expRight = plain('Правилен отговор: ' + entry.right);
  output.expMine = plain('Твоят отговор: ' + entry.answer);
  output.k = output.k + 1;
})();
