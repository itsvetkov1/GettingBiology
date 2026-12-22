// sub/tap_answer.yaml, before a wrong card is tapped. One script, MODE from env:
//   right: the text of the right card (output.letter) is remembered in output.rightText;
//   wrong: the question, the text of the card to tap and the right text are remembered for the results list.
// The copied text is the card as the app describes it, "Б. text"; the letter and ". " are removed.
(function () {
  function cardText(letter) {
    var text = String(maestro.copiedText || '');
    var head = letter + '. ';
    if (text.indexOf(head) !== 0) {
      throw new Error('The card should start with "' + head + '": "' + text + '"');
    }
    return text.slice(head.length).trim();
  }
  if (MODE === 'right') {
    output.rightText = cardText(output.letter);
    return;
  }
  output.wrongTexts = output.wrongTexts.concat([{
    question: output.lastQuestion,
    answer: cardText(output.wrongLetter),
    right: output.rightText
  }]);
})();
