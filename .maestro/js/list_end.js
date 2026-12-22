// flow 04: the end of the results list is reached when the last question is on screen.
// Sets output.lastRegex (a selector for the question answered last, from output.lastQuestion; spaces
// match any whitespace, a hyphen also the non-breaking one) and resets the counters of the loop.
(function () {
  if (!output.lastQuestion) {
    throw new Error('list_end: no last question is known');
  }
  var nbsp = String.fromCharCode(0xA0);
  var hyphen = String.fromCharCode(0x2011);
  var words = output.lastQuestion.split(' ').map(function (word) {
    return word.replace(/[.*+?^${}()|[\]\\]/g, '\\$&').split('-').join('[-' + hyphen + ']');
  });
  output.lastRegex = '(?s)\\s*' + words.join('[\\s' + nbsp + ']+') + '.*';
  output.endSeen = false;
  output.afterEnd = 0;
})();
