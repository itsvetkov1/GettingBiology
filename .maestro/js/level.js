// Level that follows from output.xp: level n starts at 100*n*(n-1)/2 XP.
(function () {
  var level = 1;
  while (100 * (level + 1) * level / 2 <= output.xp) {
    level = level + 1;
  }
  output.level = level;
})();
