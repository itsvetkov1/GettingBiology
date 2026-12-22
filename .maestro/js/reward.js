// Reward card of the results screen, read line by line (sub/check_reward.yaml). One script, MODE from env:
//   start  forget what was read
//   read   the copied text is one amount, "+150 XP"; the amounts come top to bottom, the first is the total
//   check  compare the amounts with output.rewardLabels / output.rewardAmounts (the lines that apply,
//          without the speed bonus, in the order of the app); sets output.total, output.speed
//   label  next label of the six: output.labelText and output.labelWanted for the visibility check
// The order of the lines is fixed by GamificationManager.kt: the speed line comes after "Без подсказки".
(function () {
  var SPEED_BONUS = 30;
  var SPEED_LABEL = 'Бонус за скорост';
  var ORDER = ['Верни отговори', 'Без грешка', 'Без подсказки', SPEED_LABEL,
    'Дневно предизвикателство', 'Бонус за поредица'];

  if (MODE === 'start') {
    output.read = [];
    output.labelIndex = 0;
    return;
  }

  if (MODE === 'read') {
    var match = /^\s*\+(\d+)\s*XP\s*$/.exec(String(maestro.copiedText || ''));
    if (!match) {
      throw new Error('Reward amount expected, the screen gave "' + maestro.copiedText + '"');
    }
    output.read = output.read.concat([parseInt(match[1], 10)]);
    return;
  }

  // the lines the flow expects, plus the same list with the speed line in its place
  var labels = output.rewardLabels;
  var amounts = output.rewardAmounts;
  if (!labels || !amounts || labels.length !== amounts.length || labels.length === 0) {
    throw new Error('check_reward: output.rewardLabels and output.rewardAmounts must be lists of the same length');
  }
  var last = -1;
  labels.forEach(function (label) {
    var at = ORDER.indexOf(label);
    if (at < 0 || at === 3 || at <= last) {
      throw new Error('check_reward: "' + label + '" is unknown, the speed line, or out of order');
    }
    last = at;
  });
  var speedAt = labels.length;
  for (var i = 0; i < labels.length; i++) {
    if (ORDER.indexOf(labels[i]) > 3) {
      speedAt = i;
      break;
    }
  }
  var withSpeed = {
    labels: labels.slice(0, speedAt).concat([SPEED_LABEL], labels.slice(speedAt)),
    amounts: amounts.slice(0, speedAt).concat([SPEED_BONUS], amounts.slice(speedAt))
  };
  var without = { labels: labels.slice(), amounts: amounts.slice() };

  if (MODE === 'check') {
    var read = output.read;
    if (read.length === 0) {
      throw new Error('Reward card: no amount was found on the screen');
    }
    var lines = read.slice(1);
    var sum = lines.reduce(function (a, b) { return a + b; }, 0);
    if (read[0] !== sum) {
      throw new Error('Reward card: the total is +' + read[0] + ' but the lines read add up to ' + sum +
        ' (' + lines.join(', ') + ')');
    }
    var same = function (a, b) { return a.length === b.length && a.every(function (v, k) { return v === b[k]; }); };
    var chosen = null;
    if (same(lines, without.amounts)) {
      chosen = without;
      output.speed = 0;
    } else if (same(lines, withSpeed.amounts)) {
      chosen = withSpeed;
      output.speed = SPEED_BONUS;
    } else {
      throw new Error('Reward card: the amounts top to bottom are ' + lines.join(', ') + ' but ' +
        without.amounts.join(', ') + ' (' + without.labels.join(' / ') + ') or, with the speed bonus, ' +
        withSpeed.amounts.join(', ') + ' were expected');
    }
    output.total = read[0];
    output.shownLabels = chosen.labels;
    return;
  }

  if (MODE === 'label') {
    var label = ORDER[output.labelIndex];
    output.labelText = label;
    output.labelWanted = output.shownLabels.indexOf(label) >= 0;
    output.labelIndex = output.labelIndex + 1;
    return;
  }
  throw new Error('reward.js: unknown MODE ' + MODE);
})();
