package com.example

import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.pow
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.sin
import kotlin.math.PI

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val gameViewModel: GameViewModel = viewModel()
            val isDarkTheme by gameViewModel.isDarkTheme.collectAsState()

            MyApplicationTheme(darkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(viewModel = gameViewModel)
                }
            }
        }
    }
}

// ==========================================
// GAME ENGINE & MATHEMATICAL UTILS
// ==========================================
object GameEngine {
    data class MoveResult(val grid: Array<IntArray>, val scoreAdded: Int, val moved: Boolean)

    private fun slideLeftRow(row: IntArray): Pair<IntArray, Int> {
        val size = row.size
        val filtered = row.filter { it != 0 }.toIntArray()
        val temp = IntArray(size) { 0 }
        for (i in filtered.indices) {
            temp[i] = filtered[i]
        }

        val result = IntArray(size) { 0 }
        var score = 0
        var i = 0
        var writeIdx = 0
        while (i < size) {
            if (temp[i] == 0) break
            if (i + 1 < size && temp[i] == temp[i + 1]) {
                result[writeIdx++] = temp[i] * 2
                score += temp[i] * 2
                i += 2
            } else {
                result[writeIdx++] = temp[i]
                i++
            }
        }
        return Pair(result, score)
    }

    private fun transpose(grid: Array<IntArray>): Array<IntArray> {
        val size = grid.size
        val result = Array(size) { IntArray(size) }
        for (r in 0 until size) {
            for (c in 0 until size) {
                result[c][r] = grid[r][c]
            }
        }
        return result
    }

    fun slide(grid: Array<IntArray>, direction: Int): MoveResult {
        val size = grid.size
        val nextGrid = Array(size) { IntArray(size) }
        var scoreAdded = 0

        // Directions: 0 = Up, 1 = Right, 2 = Down, 3 = Left
        when (direction) {
            3 -> { // Left
                for (r in 0 until size) {
                    val (newRow, rowScore) = slideLeftRow(grid[r])
                    nextGrid[r] = newRow
                    scoreAdded += rowScore
                }
            }
            1 -> { // Right
                for (r in 0 until size) {
                    val reversed = grid[r].reversedArray()
                    val (newRow, rowScore) = slideLeftRow(reversed)
                    nextGrid[r] = newRow.reversedArray()
                    scoreAdded += rowScore
                }
            }
            0 -> { // Up
                val transposed = transpose(grid)
                val tempGrid = Array(size) { IntArray(size) }
                for (r in 0 until size) {
                    val (newRow, rowScore) = slideLeftRow(transposed[r])
                    tempGrid[r] = newRow
                    scoreAdded += rowScore
                }
                val backTransposed = transpose(tempGrid)
                for (r in 0 until size) {
                    nextGrid[r] = backTransposed[r]
                }
            }
            2 -> { // Down
                val transposed = transpose(grid)
                val tempGrid = Array(size) { IntArray(size) }
                for (r in 0 until size) {
                    val reversed = transposed[r].reversedArray()
                    val (newRow, rowScore) = slideLeftRow(reversed)
                    tempGrid[r] = newRow.reversedArray()
                    scoreAdded += rowScore
                }
                val backTransposed = transpose(tempGrid)
                for (r in 0 until size) {
                    nextGrid[r] = backTransposed[r]
                }
            }
        }

        var moved = false
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (nextGrid[r][c] != grid[r][c]) {
                    moved = true
                    break
                }
            }
        }

        return MoveResult(nextGrid, scoreAdded, moved)
    }

    fun spawnRandomTile(grid: Array<IntArray>): Array<IntArray> {
        val size = grid.size
        val emptyCells = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (grid[r][c] == 0) {
                    emptyCells.add(Pair(r, c))
                }
            }
        }
        if (emptyCells.isNotEmpty()) {
            val (r, c) = emptyCells.random()
            val nextGrid = Array(size) { IntArray(size) }
            for (i in 0 until size) {
                nextGrid[i] = grid[i].clone()
            }
            nextGrid[r][c] = if (Math.random() < 0.9) 2 else 4
            return nextGrid
        }
        return grid
    }

    fun isGameOver(grid: Array<IntArray>): Boolean {
        val size = grid.size
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (grid[r][c] == 0) return false
                if (r + 1 < size && grid[r][c] == grid[r + 1][c]) return false
                if (c + 1 < size && grid[r][c] == grid[r][c + 1]) return false
            }
        }
        return true
    }

    fun getHighestTile(grid: Array<IntArray>): Int {
        var max = 0
        for (r in grid.indices) {
            for (c in grid[r].indices) {
                if (grid[r][c] > max) max = grid[r][c]
            }
        }
        return max
    }

    // Dynamic programmatically-generated winding Snake Weights for heuristics
    private fun getSnakeWeights(size: Int): Array<DoubleArray> {
        val weights = Array(size) { DoubleArray(size) }
        var currentWeight = 10000.0
        for (r in 0 until size) {
            val cols = if (r % 2 == 0) 0 until size else (size - 1) downTo 0
            for (c in cols) {
                weights[r][c] = currentWeight
                currentWeight *= 0.5
            }
        }
        return weights
    }

    // Heuristic Evaluation function for 2048 AI Solver
    fun evaluateGrid(grid: Array<IntArray>): Double {
        val size = grid.size
        val weights = getSnakeWeights(size)
        var score = 0.0
        var emptyCount = 0

        for (r in 0 until size) {
            for (c in 0 until size) {
                val value = grid[r][c]
                if (value == 0) {
                    emptyCount++
                    continue
                }
                // Factor 1: Position Weights
                score += value * weights[r][c]

                // Factor 2: Monotonicity along row/column
                if (r + 1 < size && grid[r + 1][c] != 0) {
                    val diff = abs(value - grid[r + 1][c])
                    score -= diff * 2.0
                }
                if (c + 1 < size && grid[r][c + 1] != 0) {
                    val diff = abs(value - grid[r][c + 1])
                    score -= diff * 2.0
                }
            }
        }

        // Factor 3: Empty spaces incentive
        score += emptyCount * 2500.0

        return score
    }

    // AI Solver moves prediction - 2-depth Expectimax lookahead
    fun predictBestMove(grid: Array<IntArray>): Int {
        var bestMove = -1
        var bestScore = -Double.MAX_VALUE

        // Test all 4 directions (0: Up, 1: Right, 2: Down, 3: Left)
        for (m in 0..3) {
            val moveRes = slide(grid, m)
            if (!moveRes.moved) continue

            // Simulation Depth 1
            var minChanceScore = 0.0
            val emptyCells = mutableListOf<Pair<Int, Int>>()
            for (r in 0 until grid.size) {
                for (c in 0 until grid.size) {
                    if (moveRes.grid[r][c] == 0) emptyCells.add(Pair(r, c))
                }
            }

            if (emptyCells.isEmpty()) {
                minChanceScore = evaluateGrid(moveRes.grid)
            } else {
                // To keep performance ultra-fast, evaluate up to 3 random spawn options
                val sampleSize = emptyCells.size.coerceAtMost(3)
                var cumulativeScore = 0.0
                for (i in 0 until sampleSize) {
                    val (r, c) = emptyCells[i]
                    val simGrid = Array(grid.size) { IntArray(grid.size) }
                    for (k in 0 until grid.size) simGrid[k] = moveRes.grid[k].clone()
                    simGrid[r][c] = 2

                    // Depth 2 lookahead (find best response)
                    var bestResponseScore = -Double.MAX_VALUE
                    for (rm in 0..3) {
                        val responseRes = slide(simGrid, rm)
                        if (responseRes.moved) {
                            val responseScore = evaluateGrid(responseRes.grid) + responseRes.scoreAdded
                            if (responseScore > bestResponseScore) {
                                bestResponseScore = responseScore
                            }
                        }
                    }
                    if (bestResponseScore == -Double.MAX_VALUE) {
                        bestResponseScore = evaluateGrid(simGrid)
                    }
                    cumulativeScore += bestResponseScore
                }
                minChanceScore = cumulativeScore / sampleSize
            }

            val totalScore = minChanceScore + moveRes.scoreAdded
            if (totalScore > bestScore) {
                bestScore = totalScore
                bestMove = m
            }
        }

        // If no smart moves found, make any move that is valid
        if (bestMove == -1) {
            for (m in 0..3) {
                if (slide(grid, m).moved) {
                    return m
                }
            }
        }

        return bestMove
    }
}

// ==========================================
// MODELS
// ==========================================
data class CampaignLevel(
    val levelNumber: Int,
    val title: String,
    val description: String,
    val targetTile: Int,
    val boardSize: Int,
    val gameMode: String, // "Solo", "VS_AI"
    val isLocked: Boolean,
    val isCompleted: Boolean
)

data class LeaderboardEntry(
    val username: String,
    val score: Int,
    val highTile: Int,
    val date: String
)

enum class Screen {
    LOGIN,
    MAP,
    GAME,
    LEADERBOARD
}

enum class GameMode {
    SOLO,
    VS_AI,
    CAMPAIGN
}

// ==========================================
// VIEWMODEL
// ==========================================
class GameViewModel : ViewModel() {
    // Session State
    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _currentScreen = MutableStateFlow(Screen.LOGIN)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(true)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    // Interactive customization & profile features
    private val _avatarIndex = MutableStateFlow(0)
    val avatarIndex: StateFlow<Int> = _avatarIndex.asStateFlow()

    private val _funnyFeedback = MutableStateFlow("Swipe the grid tiles to begin your puzzle adventure!")
    val funnyFeedback: StateFlow<String> = _funnyFeedback.asStateFlow()

    private val _dailyChallengeCompleted = MutableStateFlow(false)
    val dailyChallengeCompleted: StateFlow<Boolean> = _dailyChallengeCompleted.asStateFlow()

    private val _isSoundEnabled = MutableStateFlow(true)
    val isSoundEnabled: StateFlow<Boolean> = _isSoundEnabled.asStateFlow()

    // Custom Dynamic Terracotta Colors
    private val _customBaseColor = MutableStateFlow(0xFF3B82F6)
    val customBaseColor: StateFlow<Long> = _customBaseColor.asStateFlow()

    private val _customGridBgColor = MutableStateFlow(0xFF1E293B)
    val customGridBgColor: StateFlow<Long> = _customGridBgColor.asStateFlow()

    private var lastMoveTime = 0L

    fun toggleSound() {
        val next = !_isSoundEnabled.value
        _isSoundEnabled.value = next
        sharedPrefs?.edit()?.putBoolean("sound_enabled", next)?.apply()
    }

    fun updateCustomColors(baseColorVal: Long, gridBgColorVal: Long) {
        _customBaseColor.value = baseColorVal
        _customGridBgColor.value = gridBgColorVal
        sharedPrefs?.edit()?.apply {
            putLong("custom_base_color", baseColorVal)
            putLong("custom_grid_bg_color", gridBgColorVal)
            apply()
        }
    }

    private val _showSettingsDialog = MutableStateFlow(false)
    val showSettingsDialog: StateFlow<Boolean> = _showSettingsDialog.asStateFlow()

    fun showSettings(show: Boolean) {
        _showSettingsDialog.value = show
    }

    // Active Game Setup State
    val activeSize = MutableStateFlow(4)
    val activeMode = MutableStateFlow(GameMode.SOLO)
    val activeLevelNum = MutableStateFlow(1)

    // Player Grid State
    private val _grid = MutableStateFlow(Array(4) { IntArray(4) })
    val grid: StateFlow<Array<IntArray>> = _grid.asStateFlow()

    private val _score = MutableStateFlow(0)
    val score: StateFlow<Int> = _score.asStateFlow()

    private val _bestScore = MutableStateFlow(0)
    val bestScore: StateFlow<Int> = _bestScore.asStateFlow()

    // Undo Backups
    private val _previousGrid = MutableStateFlow<Array<IntArray>?>(null)
    private val _previousScore = MutableStateFlow(0)

    // UI overlays
    private val _isGameOver = MutableStateFlow(false)
    val isGameOver: StateFlow<Boolean> = _isGameOver.asStateFlow()

    private val _isGameWon = MutableStateFlow(false)
    val isGameWon: StateFlow<Boolean> = _isGameWon.asStateFlow()

    private val _showConfetti = MutableStateFlow(false)
    val showConfetti: StateFlow<Boolean> = _showConfetti.asStateFlow()

    private val _winStreak = MutableStateFlow(0)
    val winStreak: StateFlow<Int> = _winStreak.asStateFlow()

    private var reached2048InCurrentGame = false

    private var highScoreAtStart = 0

    fun triggerConfetti() {
        _showConfetti.value = true
    }

    fun clearConfetti() {
        _showConfetti.value = false
    }

    private val _targetReachedThisSession = MutableStateFlow(false)

    // AI Solver State
    private val _isAiSolving = MutableStateFlow(false)
    val isAiSolving: StateFlow<Boolean> = _isAiSolving.asStateFlow()

    private val _aiDelayMs = MutableStateFlow(350L)
    val aiDelayMs: StateFlow<Long> = _aiDelayMs.asStateFlow()

    // Multiplayer VS AI Grid State
    private val _aiOpponentGrid = MutableStateFlow(Array(4) { IntArray(4) })
    val aiOpponentGrid: StateFlow<Array<IntArray>> = _aiOpponentGrid.asStateFlow()

    private val _aiOpponentScore = MutableStateFlow(0)
    val aiOpponentScore: StateFlow<Int> = _aiOpponentScore.asStateFlow()

    private val _isAiOpponentOver = MutableStateFlow(false)
    val isAiOpponentOver: StateFlow<Boolean> = _isAiOpponentOver.asStateFlow()

    // Campaign levels list
    private val _campaignLevels = MutableStateFlow<List<CampaignLevel>>(emptyList())
    val campaignLevels: StateFlow<List<CampaignLevel>> = _campaignLevels.asStateFlow()

    // Global / Local Leaderboard list
    private val _leaderboardEntries = MutableStateFlow<List<LeaderboardEntry>>(emptyList())
    val leaderboardEntries: StateFlow<List<LeaderboardEntry>> = _leaderboardEntries.asStateFlow()

    private var aiJob: Job? = null
    private var opponentJob: Job? = null
    private var sharedPrefs: android.content.SharedPreferences? = null

    init {
        // Initialize default campaign levels
        resetCampaignLevels()
    }

    private fun getTodayKey(): String {
        val daysSinceEpoch = System.currentTimeMillis() / (1000 * 60 * 60 * 24)
        return "day_$daysSinceEpoch"
    }

    fun cycleAvatar() {
        val next = (_avatarIndex.value + 1) % 6
        _avatarIndex.value = next
        val name = _username.value
        sharedPrefs?.edit()?.putInt("avatar_index_$name", next)?.apply()
    }

    fun completeDailyChallenge() {
        val name = _username.value
        val challengeDateKey = "daily_challenge_completed_${name}_${getTodayKey()}"
        sharedPrefs?.edit()?.putBoolean(challengeDateKey, true)?.apply()
        _dailyChallengeCompleted.value = true
        // Add 500 bonus points to player high score
        val bonus = _bestScore.value + 500
        _bestScore.value = bonus
        saveBestScore(bonus)
    }

    fun initPrefs(context: Context) {
        sharedPrefs = context.getSharedPreferences("2048_prefs", Context.MODE_PRIVATE)
        // Load logged-in username
        val savedName = sharedPrefs?.getString("username", "") ?: ""
        if (savedName.isNotEmpty()) {
            _username.value = savedName
            _avatarIndex.value = sharedPrefs?.getInt("avatar_index_$savedName", 0) ?: 0
            val challengeDateKey = "daily_challenge_completed_${savedName}_${getTodayKey()}"
            _dailyChallengeCompleted.value = sharedPrefs?.getBoolean(challengeDateKey, false) ?: false
            loadWinStreak()
            _currentScreen.value = Screen.MAP
        }

        // Load Dark mode
        _isDarkTheme.value = sharedPrefs?.getBoolean("dark_theme", true) ?: true

        // Load Sound setting
        _isSoundEnabled.value = sharedPrefs?.getBoolean("sound_enabled", true) ?: true

        // Load Custom dynamic terracotta colors
        _customBaseColor.value = sharedPrefs?.getLong("custom_base_color", 0xFF3B82F6) ?: 0xFF3B82F6
        _customGridBgColor.value = sharedPrefs?.getLong("custom_grid_bg_color", 0xFF1E293B) ?: 0xFF1E293B

        // Load Campaign level unlocks
        loadCampaignProgress()

        // Load Leaderboard entries
        loadLeaderboard()
    }

    fun toggleTheme() {
        val newVal = !_isDarkTheme.value
        _isDarkTheme.value = newVal
        sharedPrefs?.edit()?.putBoolean("dark_theme", newVal)?.apply()
    }

    fun setUsername(name: String) {
        val trimmed = name.trim()
        _username.value = trimmed
        sharedPrefs?.edit()?.putString("username", trimmed)?.apply()
        _avatarIndex.value = sharedPrefs?.getInt("avatar_index_$trimmed", 0) ?: 0
        val challengeDateKey = "daily_challenge_completed_${trimmed}_${getTodayKey()}"
        _dailyChallengeCompleted.value = sharedPrefs?.getBoolean(challengeDateKey, false) ?: false
        _currentScreen.value = Screen.MAP
        loadBestScore()
        loadWinStreak()
        loadCampaignProgress()
    }

    fun logout() {
        _username.value = ""
        sharedPrefs?.edit()?.putString("username", "")?.apply()
        _currentScreen.value = Screen.LOGIN
    }

    fun setScreen(screen: Screen) {
        _currentScreen.value = screen
        if (screen == Screen.MAP) {
            stopAiSolver()
            stopOpponentAi()
        }
    }

    // ==========================================
    // GAME CORE CONTROLS
    // ==========================================
    fun startNewGame(size: Int, mode: GameMode, levelNum: Int = 1) {
        stopAiSolver()
        stopOpponentAi()

        activeSize.value = size
        activeMode.value = mode
        activeLevelNum.value = levelNum

        // Setup Board
        var newGrid = Array(size) { IntArray(size) { 0 } }
        newGrid = GameEngine.spawnRandomTile(newGrid)
        newGrid = GameEngine.spawnRandomTile(newGrid)
        _grid.value = newGrid

        _score.value = 0
        _isGameOver.value = false
        _isGameWon.value = false
        _targetReachedThisSession.value = false
        _previousGrid.value = null
        reached2048InCurrentGame = false

        loadBestScore()
        highScoreAtStart = _bestScore.value

        // If VS AI, setup Opponent grid
        if (mode == GameMode.VS_AI) {
            setupAiOpponent(size)
        }

        _currentScreen.value = Screen.GAME
        saveGameState()
    }

    fun makeMove(direction: Int) {
        val now = System.currentTimeMillis()
        if (now - lastMoveTime < 150L) return // Throttle moves to 150ms
        lastMoveTime = now

        if (_isGameOver.value || _isGameWon.value && activeMode.value == GameMode.CAMPAIGN) return

        val size = activeSize.value
        val current = _grid.value

        // Backup for Undo
        val backup = Array(size) { IntArray(size) }
        for (i in 0 until size) {
            backup[i] = current[i].clone()
        }
        val prevScore = _score.value

        // Slide
        val result = GameEngine.slide(current, direction)
        if (result.moved) {
            _previousGrid.value = backup
            _previousScore.value = prevScore

            var nextGrid = GameEngine.spawnRandomTile(result.grid)
            _grid.value = nextGrid
            _score.value += result.scoreAdded

            // Check Best Score
            if (_score.value > _bestScore.value) {
                _bestScore.value = _score.value
                saveBestScore(_score.value)
            }

            // Check Win Threshold
            val highest = GameEngine.getHighestTile(nextGrid)
            val winTarget = getWinTarget()

            // Check Win Streak Increment
            if (highest >= 2048 && !reached2048InCurrentGame) {
                reached2048InCurrentGame = true
                val newStreak = _winStreak.value + 1
                _winStreak.value = newStreak
                saveWinStreak(newStreak)
            }

            if (highest >= winTarget && !_targetReachedThisSession.value) {
                _targetReachedThisSession.value = true
                _isGameWon.value = true
                if (activeMode.value == GameMode.CAMPAIGN) {
                    completeCampaignLevel(activeLevelNum.value)
                }
                if (activeLevelNum.value == 999) {
                    completeDailyChallenge()
                }
            }

            // Confetti Triggers for Celebrations
            val maxTileBefore = GameEngine.getHighestTile(current)
            val merged2048 = maxTileBefore < 2048 && highest >= 2048
            val crossedHighScore = prevScore <= highScoreAtStart && _score.value > highScoreAtStart && highScoreAtStart > 0
            val justWon = highest >= winTarget && !_targetReachedThisSession.value

            if (merged2048 || crossedHighScore || justWon) {
                triggerConfetti()
                if (crossedHighScore) {
                    highScoreAtStart = Int.MAX_VALUE
                }
            }

            // Generate reactive funny commentary feedback
            if (Math.random() < 0.20) {
                val quotes = listOf(
                    "Your brain has entered potato mode 🥔",
                    "Nice moves... suspiciously lucky 🤨",
                    "The tiles fear you now 😈",
                    "You are 3 mistakes away from crying 😂",
                    "Congratulations, you confused the numbers!",
                    "OG Bot is sweating. Or it's just overheating. 🤖",
                    "Is that a mathematical strategy or button-mashing? 🤔",
                    "A 2048 genius in the making! 🚀",
                    "Wait, is that a legal move? 😳",
                    "Look at those beautiful terracotta merges! ✨"
                )
                _funnyFeedback.value = quotes.random()
            }

            // Check Game Over
            if (GameEngine.isGameOver(nextGrid)) {
                _isGameOver.value = true
                submitScoreToLeaderboard(_score.value, highest)
                if (!reached2048InCurrentGame) {
                    _winStreak.value = 0
                    saveWinStreak(0)
                }
            }

            if (_isSoundEnabled.value) {
                when {
                    _isGameWon.value -> SoundEngine.playVictory()
                    _isGameOver.value -> SoundEngine.playGameOver()
                    result.scoreAdded > 0 -> SoundEngine.playMerge()
                    else -> SoundEngine.playMove()
                }
            }

            saveGameState()
        }
    }

    fun undoMove() {
        val backup = _previousGrid.value
        if (backup != null) {
            _grid.value = backup
            _score.value = _previousScore.value
            _isGameOver.value = false
            _previousGrid.value = null
            saveGameState()
        }
    }

    fun changeAiDelay(delay: Long) {
        _aiDelayMs.value = delay
    }

    // ==========================================
    // AI AUTO-SOLVER COROUTINES
    // ==========================================
    fun toggleAiSolver() {
        if (_isAiSolving.value) {
            stopAiSolver()
        } else {
            startAiSolver()
        }
    }

    private fun startAiSolver() {
        _isAiSolving.value = true
        aiJob = CoroutineScope(Dispatchers.Main).launch {
            while (_isAiSolving.value && !_isGameOver.value) {
                val nextMove = GameEngine.predictBestMove(_grid.value)
                if (nextMove != -1) {
                    makeMove(nextMove)
                } else {
                    break
                }
                delay(_aiDelayMs.value)
            }
            _isAiSolving.value = false
        }
    }

    private fun stopAiSolver() {
        _isAiSolving.value = false
        aiJob?.cancel()
        aiJob = null
    }

    // ==========================================
    // MULTIPLAYER VS AI SYSTEM
    // ==========================================
    private fun setupAiOpponent(size: Int) {
        var opGrid = Array(size) { IntArray(size) { 0 } }
        opGrid = GameEngine.spawnRandomTile(opGrid)
        opGrid = GameEngine.spawnRandomTile(opGrid)
        _aiOpponentGrid.value = opGrid
        _aiOpponentScore.value = 0
        _isAiOpponentOver.value = false

        opponentJob = CoroutineScope(Dispatchers.Main).launch {
            while (activeMode.value == GameMode.VS_AI && !_isAiOpponentOver.value && !_isGameOver.value) {
                delay(1200L) // AI makes moves every 1.2s
                val currentOp = _aiOpponentGrid.value
                val nextMove = GameEngine.predictBestMove(currentOp)
                if (nextMove != -1) {
                    val slideRes = GameEngine.slide(currentOp, nextMove)
                    if (slideRes.moved) {
                        var nextOp = GameEngine.spawnRandomTile(slideRes.grid)
                        _aiOpponentGrid.value = nextOp
                        _aiOpponentScore.value += slideRes.scoreAdded

                        if (GameEngine.isGameOver(nextOp)) {
                            _isAiOpponentOver.value = true
                        }

                        // Check AI Target Win
                        val maxTile = GameEngine.getHighestTile(nextOp)
                        if (maxTile >= getWinTarget()) {
                            _isGameOver.value = true // AI beat the player
                        }
                    }
                } else {
                    _isAiOpponentOver.value = true
                }
            }
        }
    }

    private fun stopOpponentAi() {
        opponentJob?.cancel()
        opponentJob = null
    }

    // ==========================================
    // PERSISTENCE & DATA MANAGEMENT
    // ==========================================
    private fun loadBestScore() {
        val size = activeSize.value
        val mode = activeMode.value.name
        val key = "best_${_username.value}_${size}_$mode"
        _bestScore.value = sharedPrefs?.getInt(key, 0) ?: 0
    }

    private fun saveBestScore(score: Int) {
        val size = activeSize.value
        val mode = activeMode.value.name
        val key = "best_${_username.value}_${size}_$mode"
        sharedPrefs?.edit()?.putInt(key, score)?.apply()
    }

    private fun loadWinStreak() {
        val key = "win_streak_${_username.value}"
        _winStreak.value = sharedPrefs?.getInt(key, 0) ?: 0
    }

    private fun saveWinStreak(streak: Int) {
        val key = "win_streak_${_username.value}"
        sharedPrefs?.edit()?.putInt(key, streak)?.apply()
    }

    private fun saveGameState() {
        val editor = sharedPrefs?.edit() ?: return
        val size = activeSize.value
        val mode = activeMode.value.name

        // Serialize current grid to JSON
        val gridArray = JSONArray()
        for (r in 0 until size) {
            val rowArray = JSONArray()
            for (c in 0 until size) {
                rowArray.put(_grid.value[r][c])
            }
            gridArray.put(rowArray)
        }

        editor.putString("saved_grid", gridArray.toString())
        editor.putInt("saved_score", _score.value)
        editor.putInt("saved_size", size)
        editor.putString("saved_mode", mode)
        editor.putInt("saved_level", activeLevelNum.value)
        editor.apply()
    }

    fun loadGameState() {
        val gridStr = sharedPrefs?.getString("saved_grid", null) ?: return
        val scoreVal = sharedPrefs?.getInt("saved_score", 0) ?: 0
        val size = sharedPrefs?.getInt("saved_size", 4) ?: 4
        val modeStr = sharedPrefs?.getString("saved_mode", GameMode.SOLO.name) ?: GameMode.SOLO.name
        val levelNum = sharedPrefs?.getInt("saved_level", 1) ?: 1

        try {
            val gridArray = JSONArray(gridStr)
            val loadedGrid = Array(size) { IntArray(size) }
            for (r in 0 until size) {
                val rowArray = gridArray.getJSONArray(r)
                for (c in 0 until size) {
                    loadedGrid[r][c] = rowArray.getInt(c)
                }
            }

            activeSize.value = size
            activeMode.value = GameMode.valueOf(modeStr)
            activeLevelNum.value = levelNum
            _grid.value = loadedGrid
            _score.value = scoreVal
            _isGameOver.value = GameEngine.isGameOver(loadedGrid)
            _isGameWon.value = false
            _targetReachedThisSession.value = false
            reached2048InCurrentGame = GameEngine.getHighestTile(loadedGrid) >= 2048

            loadBestScore()
            highScoreAtStart = _bestScore.value
            _currentScreen.value = Screen.GAME
        } catch (e: Exception) {
            Log.e("GameViewModel", "Failed to restore game state", e)
        }
    }

    private fun loadCampaignProgress() {
        val levels = mutableListOf<CampaignLevel>()
        val defaultLevels = getInitialCampaignLevels()

        for (l in defaultLevels) {
            val completedKey = "level_completed_${_username.value}_${l.levelNumber}"
            val isCompleted = sharedPrefs?.getBoolean(completedKey, false) ?: false

            // Mark unlock state. Level 1 is always unlocked, other levels unlock if the previous is completed.
            val isLocked = if (l.levelNumber == 1) {
                false
            } else {
                val prevCompletedKey = "level_completed_${_username.value}_${l.levelNumber - 1}"
                !(sharedPrefs?.getBoolean(prevCompletedKey, false) ?: false)
            }

            levels.add(l.copy(isCompleted = isCompleted, isLocked = isLocked))
        }
        _campaignLevels.value = levels
    }

    private fun completeCampaignLevel(levelNum: Int) {
        val key = "level_completed_${_username.value}_$levelNum"
        sharedPrefs?.edit()?.putBoolean(key, true)?.apply()
        loadCampaignProgress()
    }

    private fun resetCampaignLevels() {
        _campaignLevels.value = getInitialCampaignLevels()
    }

    private fun getInitialCampaignLevels() = listOf(
        CampaignLevel(1, "🐣 Tile Toddler", "Let's crawl before we walk. Achieve 64 on a 4x4 grid.", 64, 4, "Solo", isLocked = false, isCompleted = false),
        CampaignLevel(2, "🍞 Toast Beginner", "Warm up your synapses. Form a 128 tile.", 128, 4, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(3, "🧩 Little Tile Goblin", "First match against OG Bot! Race to 128.", 128, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(4, "🐌 Slow Slider", "Chill pace. Get the 256 tile on 4x4.", 256, 4, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(5, "🥔 Potato Mover", "Expand your horizons. 256 tile on 5x5.", 256, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(6, "🐒 Monkey With Math", "OG Bot is waiting. Get 256 on a 4x4 grid.", 256, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(7, "🍕 Pizza Puzzle Pro", "Bigger board, bigger goals. Get 512 on 5x5.", 512, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(8, "🦥 Almost Awake", "Can you beat OG Bot to 512 on 4x4?", 512, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(9, "😎 Tile Vibe Starter", "Smooth sailing. Get 512 on a 5x5 grid.", 512, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(10, "🧠 Tiny Brain Activated", "Big milestone! 1024 tile on a 4x4 grid.", 1024, 4, "Solo", isLocked = true, isCompleted = false),

        CampaignLevel(11, "🥤 Soda Brain", "Carbonated matches. Race OG to 512 on 4x4.", 512, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(12, "🦊 Sneaky Slider", "Foxy strategies. 1024 tile on a 5x5 board.", 1024, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(13, "🍔 Burger Brainiac", "Thick layers of tiles. Race OG to 1024 on 4x4.", 1024, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(14, "🧙‍♂️ Wizard of Random Moves", "Cast spellbinding moves. 1024 tile on 5x5.", 1024, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(15, "🐸 Frog Jump Genius", "Hop over obstacles. Beat OG to 1024 on 4x4.", 1024, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(16, "🚀 Accidental Rocket Scientist", "Giant 6x6 board! Reach 2048.", 2048, 6, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(17, "🦄 Unicorn Calculator", "Magical math skills. Reach 2048 on 5x5.", 2048, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(18, "🍟 French Fry Strategist", "Salty tactics. Race OG to 1024 on 5x5.", 1024, 5, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(19, "🤓 Certified Tile Nerd", "Standard nerd test. 2048 on 4x4 grid.", 2048, 4, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(20, "🏆 Professional Button Masher", "Spam and win? Race OG to 2048 on 4x4.", 2048, 4, "VS_AI", isLocked = true, isCompleted = false),

        CampaignLevel(21, "🔥 Tile Trouble Maker", "Setting the board on fire! 2048 on 5x5.", 2048, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(22, "🧨 Chaos Coordinator", "Handle the explosions. Race OG to 2048 on 5x5.", 2048, 5, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(23, "🐉 Dragon of Bad Decisions", "Can you recover from mistakes? Race OG to 2048 on 4x4.", 2048, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(24, "🧠 Big Brain Energy", "Pure intellect. 4096 on a 5x5 board.", 4096, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(25, "🕵️ Tile Detective", "Inspect the patterns on a huge 6x6. Get 2048.", 2048, 6, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(26, "💀 Almost Lost Again", "Near-death experience. Race OG to 4096 on 5x5.", 4096, 5, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(27, "⚡ Speedy Mistake Maker", "Fast and chaotic. 4096 tile on 6x6.", 4096, 6, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(28, "👑 King of Randomness", "Rule the RNG. Race OG to 4096 on 5x5.", 4096, 5, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(29, "🧟 Zombie Tile Walker", "Slowly marching forward. 4096 on 4x4.", 4096, 4, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(30, "🏆 2048 Madness Master", "Ultimate sanity test. Race OG to 4096 on 4x4.", 4096, 4, "VS_AI", isLocked = true, isCompleted = false),

        CampaignLevel(31, "🧙 Supreme Tile Wizard", "Conjure legendary tiles. 4096 on 5x5 grid.", 4096, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(32, "🤖 Calculator Destroyer", "Break the machines! Race OG to 4096 on 5x5.", 4096, 5, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(33, "🦖 Dinosaur Thinker", "Prehistoric intelligence. 8192 on 6x6.", 8192, 6, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(34, "🌪️ Swiper Tornado", "Hurricane-strength swipes. Race OG to 4096 on 6x6.", 4096, 6, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(35, "🧌 Tile Monster", "Feed the board. Reach 8192 on 5x5.", 8192, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(36, "🛸 Alien Brain Mode", "Extraterrestrial moves. Race OG to 4096 on 4x4.", 4096, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(37, "🧊 Ice Cold Strategist", "Nerves of steel. 8192 tile on 5x5.", 8192, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(38, "🐙 Eight-Armed Planner", "Multitasking god. Race OG to 8192 on 5x5.", 8192, 5, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(39, "🌋 Volcano Brain", "Erupting with strategy. 8192 tile on 4x4.", 8192, 4, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(40, "👑 The Tile Emperor", "Rule the realm. Race OG to 8192 on 4x4.", 8192, 4, "VS_AI", isLocked = true, isCompleted = false),

        CampaignLevel(41, "💎 2048 Legend-ish", "Almost a god. Reach 8192 on a 5x5 board.", 8192, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(42, "🧠 Brain Overclocked", "Fans spinning at max! Race OG to 8192 on 5x5.", 8192, 5, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(43, "🚀 NASA Tile Engineer", "Rocket-propelled math. 16384 on 6x6 board.", 16384, 6, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(44, "🐐 Greatest Tile Of All Time", "Show OG who is GOAT. Race to 8192 on 6x6.", 8192, 6, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(45, "👑 Lord of the Tiles", "The One Ring of puzzles. 16384 on 5x5.", 16384, 5, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(46, "💀 The Impossible Human", "Beating all odds. Get 16384 on 4x4 grid.", 16384, 4, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(47, "🤯 Reality Breaker", "Bend space and time. Race OG to 16384 on 4x4.", 16384, 4, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(48, "🌌 Cosmic Tile Goblin", "Star-gazing strategies. Race OG to 16384 on 5x5.", 16384, 5, "VS_AI", isLocked = true, isCompleted = false),
        CampaignLevel(49, "🏆 2048 God Mode", "Ascend to divinity. Get 32768 on a massive 6x6.", 32768, 6, "Solo", isLocked = true, isCompleted = false),
        CampaignLevel(50, "🐐 The One Who Finally Won", "The ultimate destiny! Race OG to 32768 on 5x5.", 32768, 5, "VS_AI", isLocked = true, isCompleted = false)
    )

    private fun loadLeaderboard() {
        val entriesStr = sharedPrefs?.getString("leaderboard_json", null)
        val list = mutableListOf<LeaderboardEntry>()

        if (entriesStr != null) {
            try {
                val array = JSONArray(entriesStr)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    list.add(
                        LeaderboardEntry(
                            obj.getString("username"),
                            obj.getInt("score"),
                            obj.getInt("highTile"),
                            obj.getString("date")
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e("GameViewModel", "Error loading leaderboard", e)
            }
        } else {
            // Default simulated Firebase global records to look gorgeous out of the box!
            list.addAll(
                listOf(
                    LeaderboardEntry("ZenMaster2048", 124890, 8192, "14 Jul 2026"),
                    LeaderboardEntry("TerracottaWarrior", 98560, 4096, "13 Jul 2026"),
                    LeaderboardEntry("SlickSlayer", 65420, 2048, "12 Jul 2026"),
                    LeaderboardEntry("PeachPower", 42380, 1024, "10 Jul 2026"),
                    LeaderboardEntry("AlphaZero2048", 38900, 1024, "09 Jul 2026")
                )
            )
            saveLeaderboard(list)
        }
        _leaderboardEntries.value = list.sortedByDescending { it.score }
    }

    private fun saveLeaderboard(list: List<LeaderboardEntry>) {
        val array = JSONArray()
        for (e in list) {
            val obj = JSONObject()
            obj.put("username", e.username)
            obj.put("score", e.score)
            obj.put("highTile", e.highTile)
            obj.put("date", e.date)
            array.put(obj)
        }
        sharedPrefs?.edit()?.putString("leaderboard_json", array.toString())?.apply()
    }

    private fun submitScoreToLeaderboard(score: Int, highTile: Int) {
        val newList = _leaderboardEntries.value.toMutableList()
        val formattedDate = "14 Jul 2026"
        newList.add(LeaderboardEntry(_username.value, score, highTile, formattedDate))
        val sorted = newList.sortedByDescending { it.score }.take(10) // Keep top 10
        _leaderboardEntries.value = sorted
        saveLeaderboard(sorted)
    }

    private fun getWinTarget(): Int {
        if (activeLevelNum.value == 999) return 1024
        return if (activeMode.value == GameMode.CAMPAIGN) {
            val lvl = _campaignLevels.value.find { it.levelNumber == activeLevelNum.value }
            lvl?.targetTile ?: 2048
        } else {
            2048
        }
    }
}

// ==========================================
// NAVIGATION DELEGATE
// ==========================================
@Composable
fun AppNavigation(viewModel: GameViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.initPrefs(context)
    }

    val screen by viewModel.currentScreen.collectAsState()
    val showSettingsDialog by viewModel.showSettingsDialog.collectAsState()

    Crossfade(targetState = screen, label = "ScreenTransition") { currentScreen ->
        when (currentScreen) {
            Screen.LOGIN -> LoginScreen(viewModel = viewModel)
            Screen.MAP -> MapScreen(viewModel = viewModel)
            Screen.GAME -> GamePlayScreen(viewModel = viewModel)
            Screen.LEADERBOARD -> LeaderboardScreen(viewModel = viewModel)
        }
    }

    if (showSettingsDialog) {
        SettingsDialog(viewModel = viewModel)
    }
}

// ==========================================
// AESTHETIC ATELIER (Dynamic Color Customizer)
// ==========================================
fun colorToHsl(color: Color): Triple<Float, Float, Float> {
    val r = color.red
    val g = color.green
    val b = color.blue

    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)

    var h = 0f
    var s = 0f
    val l = (max + min) / 2f

    if (max != min) {
        val d = max - min
        s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        h = when (max) {
            r -> (g - b) / d + (if (g < b) 6f else 0f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        }
        h *= 60f
    }
    return Triple(h, s, l)
}

fun hslToColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - Math.abs(2f * l - 1f)) * s
    val x = c * (1f - Math.abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        (r + m).coerceIn(0f, 1f),
        (g + m).coerceIn(0f, 1f),
        (b + m).coerceIn(0f, 1f),
        1f
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(viewModel: GameViewModel) {
    val isDark by viewModel.isDarkTheme.collectAsState()
    val isSoundEnabled by viewModel.isSoundEnabled.collectAsState()
    val customBaseColorVal by viewModel.customBaseColor.collectAsState()
    val customGridBgColorVal by viewModel.customGridBgColor.collectAsState()

    val currentBaseColor = Color(customBaseColorVal)
    val currentGridColor = Color(customGridBgColorVal)

    // Parse current colors to initialize sliders
    val (initialHue, initialSat, initialLight) = remember(customBaseColorVal) {
        colorToHsl(currentBaseColor)
    }
    val (_, _, initialBgLight) = remember(customGridBgColorVal) {
        colorToHsl(currentGridColor)
    }

    var hue by remember { mutableStateOf(initialHue) }
    var saturation by remember { mutableStateOf(initialSat) }
    var lightness by remember { mutableStateOf(initialLight) }
    var bgLightness by remember { mutableStateOf(initialBgLight) }

    // Derive live preview colors
    val liveBaseColor = hslToColor(hue, saturation, lightness)
    val liveGridBgColor = hslToColor(hue, saturation * 0.4f, bgLightness)

    val primaryAccent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    AlertDialog(
        onDismissRequest = { viewModel.showSettings(false) },
        shape = RoundedCornerShape(24.dp),
        containerColor = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = "Theme Studio",
                    tint = primaryAccent,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = "Aesthetic Studio",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp,
                    color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Craft your custom interactive tile and grid colors in real time below.",
                    fontSize = 13.sp,
                    color = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
                )

                // LIVE PREVIEW BLOCK
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDark) Color(0xFF1E293B).copy(alpha = 0.5f) else Color(0xFFF1F5F9)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "LIVE BOARD PREVIEW",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        // Preview Grid Frame
                        Box(
                            modifier = Modifier
                                .size(140.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isDark) blendColors(liveGridBgColor, Color.Black, 0.85f) else liveGridBgColor)
                                .border(
                                    1.5.dp,
                                    if (isDark) blendColors(liveGridBgColor, Color.Black, 0.65f) else blendColors(liveGridBgColor, liveBaseColor, 0.25f),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // Column 1
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        // Tile with 2048
                                        val colors2048 = getColorsForValueDynamic(2048, isDark, liveBaseColor)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors2048.first),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("2048", color = colors2048.second, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        // Empty Tile
                                        val colors0 = getColorsForValueDynamic(0, isDark, liveBaseColor)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors0.first)
                                                .border(0.5.dp, if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0), RoundedCornerShape(6.dp))
                                        )
                                    }
                                }
                                // Column 2
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        // Tile with 16
                                        val colors16 = getColorsForValueDynamic(16, isDark, liveBaseColor)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors16.first),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("16", color = colors16.second, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        // Tile with 4
                                        val colors4 = getColorsForValueDynamic(4, isDark, liveBaseColor)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors4.first),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("4", color = colors4.second, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // EARTHY PRESETS BLOCK
                Text(
                    text = "THEME PALETTE PRESETS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryAccent,
                    letterSpacing = 0.5.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val presets = listOf(
                        Triple("Classic", 15f, 0.45f),     // Red
                        Triple("Sienna", 30f, 0.55f),     // Sienna
                        Triple("Desert", 45f, 0.42f),     // Ochre/Gold
                        Triple("Sage", 110f, 0.18f),      // Green
                        Triple("Slate", 200f, 0.22f),     // Blue
                        Triple("Rose", 345f, 0.32f)       // Dusty Muted Pink
                    )

                    presets.forEach { (label, pHue, pSat) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(hslToColor(pHue, pSat, 0.45f))
                                .border(1.dp, if (hue == pHue) Color.White else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable {
                                    hue = pHue
                                    saturation = pSat
                                    lightness = 0.45f
                                    bgLightness = 0.91f
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                Divider(color = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0))

                // INTERACTIVE FINE-TUNER SLIDERS
                Text(
                    text = "FINE-TUNER SLIDERS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryAccent,
                    letterSpacing = 0.5.sp
                )

                // 1. Hue Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Base Clay Hue", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155))
                        Text("${hue.toInt()}°", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primaryAccent)
                    }
                    Slider(
                        value = hue,
                        onValueChange = { hue = it },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = primaryAccent,
                            activeTrackColor = primaryAccent.copy(alpha = 0.7f),
                            inactiveTrackColor = primaryAccent.copy(alpha = 0.15f)
                        )
                    )
                }

                // 2. Saturation Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Clay Matte Saturation", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155))
                        Text("${(saturation * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primaryAccent)
                    }
                    Slider(
                        value = saturation,
                        onValueChange = { saturation = it },
                        valueRange = 0.10f..0.80f,
                        colors = SliderDefaults.colors(
                            thumbColor = primaryAccent,
                            activeTrackColor = primaryAccent.copy(alpha = 0.7f),
                            inactiveTrackColor = primaryAccent.copy(alpha = 0.15f)
                        )
                    )
                }

                // 3. Tile Lightness
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Tile Lightness", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155))
                        Text("${(lightness * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primaryAccent)
                    }
                    Slider(
                        value = lightness,
                        onValueChange = { lightness = it },
                        valueRange = 0.25f..0.70f,
                        colors = SliderDefaults.colors(
                            thumbColor = primaryAccent,
                            activeTrackColor = primaryAccent.copy(alpha = 0.7f),
                            inactiveTrackColor = primaryAccent.copy(alpha = 0.15f)
                        )
                    )
                }

                // 4. Grid Background Brightness
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Grid Board Canvas Brightness", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155))
                        Text("${(bgLightness * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primaryAccent)
                    }
                    Slider(
                        value = bgLightness,
                        onValueChange = { bgLightness = it },
                        valueRange = 0.70f..0.96f,
                        colors = SliderDefaults.colors(
                            thumbColor = primaryAccent,
                            activeTrackColor = primaryAccent.copy(alpha = 0.7f),
                            inactiveTrackColor = primaryAccent.copy(alpha = 0.15f)
                        )
                    )
                }

                Divider(color = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0))

                // SYSTEM TOGGLES
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { viewModel.toggleTheme() }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Dark Mode", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155))
                        Text("Enable professional slate twilight theme", fontSize = 11.sp, color = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B))
                    }
                    Switch(
                        checked = isDark,
                        onCheckedChange = { viewModel.toggleTheme() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = primaryAccent,
                            checkedTrackColor = primaryAccent.copy(alpha = 0.4f)
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { viewModel.toggleSound() }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Clay Sound FX", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155))
                        Text("Play tactical haptic audio clicks on slides", fontSize = 11.sp, color = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B))
                    }
                    Switch(
                        checked = isSoundEnabled,
                        onCheckedChange = { viewModel.toggleSound() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = primaryAccent,
                            checkedTrackColor = primaryAccent.copy(alpha = 0.4f)
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.updateCustomColors(liveBaseColor.value.toLong(), liveGridBgColor.value.toLong())
                    viewModel.showSettings(false)
                },
                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Bake Design", fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFF0F172A) else Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    viewModel.updateCustomColors(0xFF3B82F6, 0xFF1E293B)
                    viewModel.showSettings(false)
                }
            ) {
                Text("Restore Default", color = primaryAccent, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

// ==========================================
// LOGIN SCREEN (Visual Glassmorphism)
// ==========================================
@Composable
fun LoginScreen(viewModel: GameViewModel) {
    var textInput by remember { mutableStateOf("") }
    val isDark by viewModel.isDarkTheme.collectAsState()

    val primaryAccent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val secondaryText = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isDark) listOf(Color(0xFF0F172A), Color(0xFF020617))
                    else listOf(Color(0xFFF8FAFC), Color(0xFFE2E8F0))
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        // Aesthetic Gradient Glowing Backdrop Orbs (Linear-style background noise)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = if (isDark) Color(0xFF38BDF8).copy(alpha = 0.12f) else Color(0xFF0284C7).copy(alpha = 0.05f),
                radius = size.width * 0.45f,
                center = Offset(size.width * 0.15f, size.height * 0.25f)
            )
            drawCircle(
                color = if (isDark) Color(0xFF8B5CF6).copy(alpha = 0.08f) else Color(0xFF14B8A6).copy(alpha = 0.04f),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.85f, size.height * 0.75f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .shadow(
                    elevation = 20.dp,
                    shape = RoundedCornerShape(24.dp),
                    clip = false
                )
                .background(
                    color = if (isDark) Color(0xFF1E293B).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(24.dp)
                )
                .border(
                    width = 1.dp,
                    color = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Elegant Glass-Pill Icon
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(
                        color = primaryAccent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .border(
                        1.dp,
                        primaryAccent.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(20.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "2048",
                    color = primaryAccent,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = (-1).sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Welcome to 2048",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                textAlign = TextAlign.Center,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = (-0.5).sp
            )

            Text(
                text = "Challenge the ultimate puzzle arena refined with smart AI opponents & campaign stages.",
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
            )

            // Input field with custom styling
            OutlinedTextField(
                value = textInput,
                onValueChange = { if (it.length <= 16) textInput = it },
                label = { Text("Your Username") },
                placeholder = { Text("E.g., PuzzlePro") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                    unfocusedTextColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                    focusedBorderColor = primaryAccent,
                    unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.12f),
                    focusedLabelColor = primaryAccent,
                    unfocusedLabelColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("username_input"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "User Icon",
                        tint = primaryAccent
                    )
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = { if (textInput.isNotBlank()) viewModel.setUsername(textInput) },
                enabled = textInput.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryAccent,
                    contentColor = if (isDark) Color(0xFF0F172A) else Color.White,
                    disabledContainerColor = if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("enter_arena_button")
            ) {
                Text(
                    text = "Enter Arena",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}

// ==========================================
// CAMPAIGN MAP SCREEN (Gorgeous Map Path)
// ==========================================
@Composable
fun MapScreen(viewModel: GameViewModel) {
    val username by viewModel.username.collectAsState()
    val campaignLevels by viewModel.campaignLevels.collectAsState()
    val isDark by viewModel.isDarkTheme.collectAsState()
    val avatarIndex by viewModel.avatarIndex.collectAsState()
    val dailyChallengeCompleted by viewModel.dailyChallengeCompleted.collectAsState()
    val bestScore by viewModel.bestScore.collectAsState()
    val isSoundEnabled by viewModel.isSoundEnabled.collectAsState()
    val winStreak by viewModel.winStreak.collectAsState()
    
    var selectedLevelForModal by remember { mutableStateOf<CampaignLevel?>(null) }

    val completedCount = campaignLevels.count { it.isCompleted }
    val progressPercent = if (campaignLevels.isNotEmpty()) completedCount.toFloat() / campaignLevels.size else 0f

    val rankLabel = when {
        completedCount < 10 -> "🐣 Tile Novice"
        completedCount < 20 -> "🦊 Nimble Slider"
        completedCount < 30 -> "🧠 Brain Architect"
        completedCount < 40 -> "🧙 Master of Tiles"
        completedCount < 50 -> "🤯 Reality Bender"
        else -> "🐐 Puzzle Legend"
    }

    val avatars = listOf("🐣", "🦊", "🧙‍♂️", "🚀", "🐉", "🤖")
    val avatarEmoji = avatars.getOrElse(avatarIndex) { "🐣" }

    val nextLevel = campaignLevels.find { !it.isCompleted && !it.isLocked } ?: campaignLevels.firstOrNull()

    val primaryAccent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val secondaryAccent = if (isDark) Color(0xFF6366F1) else Color(0xFF4F46E5)
    val cardBg = if (isDark) Color(0xFF1E293B).copy(alpha = 0.75f) else Color.White
    val borderCol = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val secondaryText = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = "Campaign Icon",
                            tint = primaryAccent,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = "2048 Hub",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp,
                            color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                            fontFamily = FontFamily.SansSerif,
                            letterSpacing = (-0.5).sp
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleTheme() }) {
                        Icon(
                            imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Theme Toggle",
                            tint = primaryAccent
                        )
                    }
                    IconButton(onClick = { viewModel.toggleSound() }) {
                        Icon(
                            imageVector = if (isSoundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = "Toggle Sound",
                            tint = primaryAccent
                        )
                    }
                    IconButton(
                        onClick = { viewModel.showSettings(true) },
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Aesthetic Settings",
                            tint = primaryAccent
                        )
                    }
                    IconButton(onClick = { viewModel.setScreen(Screen.LEADERBOARD) }) {
                        Icon(
                            imageVector = Icons.Default.Leaderboard,
                            contentDescription = "Leaderboard",
                            tint = primaryAccent
                        )
                    }
                    IconButton(onClick = { viewModel.logout() }) {
                        Icon(
                            imageVector = Icons.Default.ExitToApp,
                            contentDescription = "Logout",
                            tint = primaryAccent
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Elegant background glowing orbs (Linear style)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = primaryAccent.copy(alpha = if (isDark) 0.08f else 0.04f),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * 0.85f, size.height * 0.15f)
                )
                drawCircle(
                    color = secondaryAccent.copy(alpha = if (isDark) 0.06f else 0.03f),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.15f, size.height * 0.8f)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                // Player Profile Card
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_profile_card"),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = cardBg
                        ),
                        border = BorderStroke(1.dp, borderCol)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Clickable custom glowing avatar ring
                                Box(
                                    modifier = Modifier
                                        .bounceClickable { viewModel.cycleAvatar() }
                                        .testTag("avatar_container"),
                                    contentAlignment = Alignment.BottomEnd
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(76.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.sweepGradient(
                                                    colors = listOf(
                                                        Color(0xFF38BDF8),
                                                        Color(0xFF6366F1),
                                                        Color(0xFF8B5CF6),
                                                        Color(0xFF38BDF8)
                                                    )
                                                )
                                            )
                                            .padding(2.5.dp)
                                            .clip(CircleShape)
                                            .background(if (isDark) Color(0xFF1E293B) else Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = avatarEmoji,
                                            fontSize = 38.sp
                                        )
                                    }
                                    
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(primaryAccent)
                                            .border(1.5.dp, if (isDark) Color(0xFF1E293B) else Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Autorenew,
                                            contentDescription = "Cycle Avatar",
                                            tint = if (isDark) Color(0xFF0F172A) else Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = username,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                                        letterSpacing = (-0.5).sp
                                    )
                                    
                                    Spacer(modifier = Modifier.height(6.dp))
                                    
                                    // Rank Badge Pill
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(primaryAccent.copy(alpha = 0.12f))
                                            .border(1.dp, primaryAccent.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = rankLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryAccent
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            // Stats Grid: Best Score & Win Streak Side-by-Side
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // High Score Stat Card
                                Card(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isDark) Color(0xFF161E2E) else Color(0xFFF1F5F9)
                                    ),
                                    border = BorderStroke(1.dp, borderCol)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFFFFD54F).copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Star,
                                                contentDescription = "Star",
                                                tint = Color(0xFFFFB300),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = "BEST SCORE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = secondaryText
                                            )
                                            Text(
                                                text = "$bestScore",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                                            )
                                        }
                                    }
                                }

                                // Win Streak Stat Card
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("win_streak_stat_card"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isDark) Color(0xFF1E1B4B) else Color(0xFFEEF2F6)
                                    ),
                                    border = BorderStroke(1.dp, borderCol)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(primaryAccent.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LocalFireDepartment,
                                                contentDescription = "Fire",
                                                tint = primaryAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = "WIN STREAK",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = secondaryText
                                            )
                                            Text(
                                                text = if (winStreak > 0) "$winStreak 🔥" else "0",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (winStreak > 0) primaryAccent else (if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A))
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Progress Bar Block
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Campaign Progress",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = secondaryText
                                    )
                                    Text(
                                        text = "$completedCount / ${campaignLevels.size} (${(progressPercent * 100).toInt()}%)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = primaryAccent
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { progressPercent },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = primaryAccent,
                                    trackColor = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
                                )
                            }
                        }
                    }
                }

                // Current Campaign Quest Card
                nextLevel?.let { level ->
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color.Transparent
                            ),
                            border = BorderStroke(1.dp, borderCol)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(secondaryAccent, Color(0xFF8B5CF6))
                                        )
                                    )
                                    .padding(20.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Flag,
                                        contentDescription = "Quest",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Current Campaign Quest",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White.copy(alpha = 0.85f),
                                        letterSpacing = 0.5.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Level ${level.levelNumber}: ${level.title}",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    letterSpacing = (-0.5).sp
                                )
                                Text(
                                    text = level.description,
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Board: ${level.boardSize}x${level.boardSize}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier
                                            .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                    Text(
                                        text = "Target: ${level.targetTile}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier
                                            .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                    Text(
                                        text = "Mode: ${level.gameMode}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier
                                            .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = { viewModel.startNewGame(level.boardSize, if (level.gameMode == "VS_AI") GameMode.VS_AI else GameMode.CAMPAIGN, level.levelNumber) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = secondaryAccent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play",
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("LAUNCH LEVEL ${level.levelNumber}", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Daily Challenge Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = cardBg
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (dailyChallengeCompleted) Color(0xFF10B981) else borderCol
                        )
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = "Daily",
                                        tint = if (dailyChallengeCompleted) Color(0xFF10B981) else primaryAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Daily Challenge",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (dailyChallengeCompleted) Color(0xFF10B981) else primaryAccent
                                    )
                                }
                                if (dailyChallengeCompleted) {
                                    Box(
                                        modifier = Modifier
                                            .background(Color(0xFF10B981), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("CLAIMED +500", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Daily Brain Burner: OG's Turf 🏆",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                            )
                            Text(
                                text = "Race against OG Bot on a 5x5 grid. First to reach the 1024 tile wins the daily crown!",
                                fontSize = 12.sp,
                                color = secondaryText,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.startNewGame(5, GameMode.VS_AI, 999) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (dailyChallengeCompleted) Color(0xFF10B981) else primaryAccent,
                                    contentColor = if (dailyChallengeCompleted) Color.White else (if (isDark) Color(0xFF0F172A) else Color.White)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (dailyChallengeCompleted) Icons.Default.Check else Icons.Default.FlashOn,
                                    contentDescription = "Daily Action",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (dailyChallengeCompleted) "PLAY AGAIN (CHALLENGE OG)" else "CHALLENGE OG BOT NOW",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Classic Match Mode Heading
                item {
                    Text(
                        text = "Classic Match Mode",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                        modifier = Modifier.padding(top = 8.dp),
                        letterSpacing = (-0.5).sp
                    )
                }

                // Solo Grid Cards Row
                item {
                    Column {
                        Text(
                            text = "SOLO ARENA (Relaxed Practice)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = secondaryText,
                            modifier = Modifier.padding(bottom = 8.dp),
                            letterSpacing = 0.5.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            listOf(
                                Triple(4, "4x4 Grid", Icons.Default.Grid4x4),
                                Triple(5, "5x5 Grid", Icons.Default.Grid3x3),
                                Triple(6, "6x6 Grid", Icons.Default.ViewComfy)
                            ).forEach { (size, label, icon) ->
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(84.dp)
                                        .bounceClickable { viewModel.startNewGame(size, GameMode.SOLO) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = cardBg
                                    ),
                                    border = BorderStroke(1.dp, borderCol)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = primaryAccent,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Human vs OG Bot Arena Grid Row
                item {
                    Column {
                        Text(
                            text = "BATTLE OG BOT (Competitive Race)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = secondaryAccent,
                            modifier = Modifier.padding(bottom = 8.dp),
                            letterSpacing = 0.5.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            listOf(
                                Triple(4, "4x4 vs OG", Icons.Default.Grid4x4),
                                Triple(5, "5x5 vs OG", Icons.Default.Grid3x3),
                                Triple(6, "6x6 vs OG", Icons.Default.ViewComfy)
                            ).forEach { (size, label, icon) ->
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(84.dp)
                                        .bounceClickable { viewModel.startNewGame(size, GameMode.VS_AI) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isDark) Color(0xFF1E1B4B).copy(alpha = 0.6f) else Color(0xFFEEF2F6)
                                    ),
                                    border = BorderStroke(1.dp, secondaryAccent.copy(alpha = 0.4f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = secondaryAccent,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Restore Game Shortcut if exists
                item {
                    Button(
                        onClick = { viewModel.loadGameState() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cardBg,
                            contentColor = primaryAccent
                        ),
                        border = BorderStroke(1.dp, borderCol),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = "Restore",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Resume Saved Game State",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Campaign Journey Heading
                item {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text(
                            text = "Grand Quest Journey Map",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                            letterSpacing = (-0.5).sp
                        )
                        Text(
                            text = "Embark on the 50 level saga. Unlock titles and trophies!",
                            fontSize = 11.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = borderCol)
                    }
                }

                // Campaign level timeline items
                itemsIndexed(campaignLevels) { index, level ->
                    val isFirst = index == 0
                    val isLast = index == campaignLevels.lastIndex

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("campaign_node_${level.levelNumber}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Map Connector Graphics Column
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(48.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(1.dp, 12.dp)
                                    .background(
                                        if (isFirst) Color.Transparent
                                        else if (level.isCompleted) primaryAccent
                                        else borderCol
                                    )
                            )
                            // Circular Node Indicator
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            level.isCompleted -> primaryAccent
                                            !level.isLocked -> primaryAccent.copy(alpha = 0.2f)
                                            else -> if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
                                        }
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (level.isCompleted) Color.White.copy(alpha = 0.5f) else primaryAccent,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (level.isCompleted) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Completed",
                                        tint = if (isDark) Color(0xFF0F172A) else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else if (level.isLocked) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Locked",
                                        tint = secondaryText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Text(
                                        text = "${level.levelNumber}",
                                        color = primaryAccent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(1.dp, 12.dp)
                                    .background(
                                        if (isLast) Color.Transparent
                                        else if (level.isCompleted) primaryAccent
                                        else borderCol
                                    )
                            )
                        }

                        // Challenge Card Details
                        Spacer(modifier = Modifier.width(12.dp))
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (level.isLocked) 0.5f else 1.0f)
                                .bounceClickable(enabled = !level.isLocked) {
                                    selectedLevelForModal = level
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (level.isLocked) {
                                    if (isDark) Color(0xFF0F172A) else Color(0xFFF1F5F9)
                                } else {
                                    cardBg
                                }
                            ),
                            border = BorderStroke(1.dp, if (level.isLocked) Color.Transparent else borderCol)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Level ${level.levelNumber}: ${level.title}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (level.isLocked) secondaryText else (if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A))
                                    )
                                    Text(
                                        text = level.description,
                                        fontSize = 12.sp,
                                        color = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                                if (!level.isLocked) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowForward,
                                        contentDescription = "Play",
                                        tint = primaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Level Modal overlay
            selectedLevelForModal?.let { level ->
                AlertDialog(
                    onDismissRequest = { selectedLevelForModal = null },
                    confirmButton = {
                        Button(
                            onClick = {
                                selectedLevelForModal = null
                                viewModel.startNewGame(level.boardSize, if (level.gameMode == "VS_AI") GameMode.VS_AI else GameMode.CAMPAIGN, level.levelNumber)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Launch Challenge", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { selectedLevelForModal = null }) {
                            Text("Cancel", color = primaryAccent)
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Campaign,
                                contentDescription = "Campaign Icon",
                                tint = primaryAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Level ${level.levelNumber}: Details",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                            )
                        }
                    },
                    text = {
                        Column {
                            Text(
                                text = level.title,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = level.description,
                                fontSize = 14.sp,
                                color = secondaryText
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Board Size", fontSize = 11.sp, color = primaryAccent, fontWeight = FontWeight.Bold)
                                    Text("${level.boardSize}x${level.boardSize}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A))
                                }
                                Column {
                                    Text("Win Milestone", fontSize = 11.sp, color = primaryAccent, fontWeight = FontWeight.Bold)
                                    Text("${level.targetTile}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A))
                                }
                                Column {
                                    Text("Arena Type", fontSize = 11.sp, color = primaryAccent, fontWeight = FontWeight.Bold)
                                    Text(level.gameMode, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A))
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    containerColor = if (isDark) Color(0xFF1E293B) else Color.White
                )
            }
        }
    }
}

// ==========================================
// GAMEPLAY SCREEN (With Smooth Custom Renderers)
// ==========================================
@Composable
fun GamePlayScreen(viewModel: GameViewModel) {
    val grid by viewModel.grid.collectAsState()
    val score by viewModel.score.collectAsState()
    val bestScore by viewModel.bestScore.collectAsState()
    val isGameOver by viewModel.isGameOver.collectAsState()
    val isGameWon by viewModel.isGameWon.collectAsState()
    val isSoundEnabled by viewModel.isSoundEnabled.collectAsState()
    val showConfetti by viewModel.showConfetti.collectAsState()

    val size = viewModel.activeSize.collectAsState().value
    val mode = viewModel.activeMode.collectAsState().value
    val levelNum = viewModel.activeLevelNum.collectAsState().value

    // AI states
    val isAiSolving by viewModel.isAiSolving.collectAsState()
    val aiDelayMs by viewModel.aiDelayMs.collectAsState()

    // Multiplayer VS state
    val aiOpponentGrid by viewModel.aiOpponentGrid.collectAsState()
    val aiOpponentScore by viewModel.aiOpponentScore.collectAsState()
    val isAiOpponentOver by viewModel.isAiOpponentOver.collectAsState()

    val isDark by viewModel.isDarkTheme.collectAsState()

    val customBaseColorVal by viewModel.customBaseColor.collectAsState()
    val customGridBgColorVal by viewModel.customGridBgColor.collectAsState()
    val customBaseColor = Color(customBaseColorVal)
    val customGridBgColor = Color(customGridBgColorVal)

    val resolvedGridBg = if (isDark) blendColors(customGridBgColor, Color.Black, 0.85f) else customGridBgColor
    val resolvedGridBorder = if (isDark) blendColors(customGridBgColor, Color.Black, 0.65f) else blendColors(customGridBgColor, customBaseColor, 0.25f)

    val primaryAccent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val secondaryText = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val cardBg = if (isDark) Color(0xFF1E293B).copy(alpha = 0.7f) else Color.White
    val borderCol = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (mode == GameMode.CAMPAIGN) "Campaign Level $levelNum" else "Classic Arena",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                            letterSpacing = (-0.5).sp
                        )
                        Text(
                            text = if (mode == GameMode.VS_AI) "Race Against AI Solver" else "Solve the grid",
                            fontSize = 11.sp,
                            color = secondaryText
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.setScreen(Screen.MAP) }) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = "Map Back",
                            tint = primaryAccent,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                },
                actions = {
                    // Sound Toggle Option
                    IconButton(onClick = { viewModel.toggleSound() }) {
                        Icon(
                            imageVector = if (isSoundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = "Toggle Sound",
                            tint = primaryAccent
                        )
                    }
                    // Settings Option
                    IconButton(
                        onClick = { viewModel.showSettings(true) },
                        modifier = Modifier.testTag("game_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Aesthetic Settings",
                            tint = primaryAccent
                        )
                    }
                    // Undo Option
                    IconButton(onClick = { viewModel.undoMove() }) {
                        Icon(
                            imageVector = Icons.Default.Undo,
                            contentDescription = "Undo Move",
                            tint = primaryAccent
                        )
                    }
                    // Quick restart
                    IconButton(onClick = { viewModel.startNewGame(size, mode, levelNum) }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset Arena",
                            tint = primaryAccent
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        containerColor = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Score Panel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ScoreCard(
                        title = "SCORE",
                        score = score,
                        modifier = Modifier.weight(1f),
                        isDark = isDark
                    )
                    ScoreCard(
                        title = "BEST",
                        score = bestScore,
                        modifier = Modifier.weight(1f),
                        isDark = isDark
                    )
                }

            // VS AI Panel Metrics
            if (mode == GameMode.VS_AI) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .background(cardBg, shape = RoundedCornerShape(16.dp))
                        .border(1.dp, borderCol, shape = RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isAiOpponentOver) Color.Red else Color.Green)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "AI Opponent score: $aiOpponentScore",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                        )
                    }
                    Text(
                        text = if (isAiOpponentOver) "AI GameOver" else "AI Solving...",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isAiOpponentOver) Color.Red else primaryAccent
                    )
                }
            }

            // Interactive Main Game Grid (With Swipe gesture triggers)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(resolvedGridBg)
                    .border(
                        2.dp,
                        resolvedGridBorder,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .pointerInput(Unit) {
                        var swipeDirectionDetected = false
                        var totalX = 0f
                        var totalY = 0f
                        detectDragGestures(
                            onDragStart = {
                                swipeDirectionDetected = false
                                totalX = 0f
                                totalY = 0f
                            },
                            onDragEnd = {
                                val minThreshold = 80f
                                if (!swipeDirectionDetected) {
                                    if (abs(totalX) > abs(totalY)) {
                                        if (abs(totalX) > minThreshold) {
                                            if (totalX > 0) viewModel.makeMove(1) // Right
                                            else viewModel.makeMove(3) // Left
                                        }
                                    } else {
                                        if (abs(totalY) > minThreshold) {
                                            if (totalY > 0) viewModel.makeMove(2) // Down
                                            else viewModel.makeMove(0) // Up
                                        }
                                    }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                totalX += dragAmount.x
                                totalY += dragAmount.y
                            }
                        )
                    }
                    .padding(12.dp)
                    .testTag("game_grid"),
                contentAlignment = Alignment.Center
            ) {
                // Main Grid Layout
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (r in 0 until size) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (c in 0 until size) {
                                val value = if (r < grid.size && c < grid[r].size) grid[r][c] else 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    GridTile(value = value, isDark = isDark, baseColor = customBaseColor)
                                }
                            }
                        }
                    }
                }

                // Win Overlay Card
                if (isGameWon) {
                    GameOverlay(
                        title = if (levelNum == 999) "DAILY CONQUERED! 🏆" else "VICTORY CHALLENGE!",
                        description = if (levelNum == 999) "You defeated OG Bot and reached 1024! +500 points reward claimed!" else "You reached the level target tile successfully!",
                        buttonText = "Back to Hub",
                        isDark = isDark,
                        onDismiss = { viewModel.setScreen(Screen.MAP) }
                    )
                }

                // Game Over Overlay Card
                if (isGameOver) {
                    GameOverlay(
                        title = "GAME OVER",
                        description = "No valid moves left on the grid. Score: $score",
                        buttonText = "Back to Map",
                        isDark = isDark,
                        onDismiss = { viewModel.setScreen(Screen.MAP) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Hilarious commentary feedback bar
            val feedbackText by viewModel.funnyFeedback.collectAsState()
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = cardBg
                ),
                border = BorderStroke(1.dp, borderCol)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Chat,
                        contentDescription = "Commentary Icon",
                        tint = primaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = feedbackText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Real-time AI Opponent Mini Board
            if (mode == GameMode.VS_AI) {
                Text(
                    text = "AI OPPONENT GRID",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryAccent,
                    modifier = Modifier.padding(bottom = 8.dp),
                    letterSpacing = 0.5.sp
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(resolvedGridBg)
                        .border(
                            1.dp,
                            resolvedGridBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (r in 0 until size) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (c in 0 until size) {
                                    val value = if (r < aiOpponentGrid.size && c < aiOpponentGrid[r].size) aiOpponentGrid[r][c] else 0
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    ) {
                                        MiniGridTile(value = value, isDark = isDark, baseColor = customBaseColor)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Interactive AI Auto Solver Controller Drawer
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = cardBg
                ),
                border = BorderStroke(1.dp, borderCol)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.SmartToy,
                                contentDescription = "AI Solver",
                                tint = primaryAccent,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "AI Autopilot Solver",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                                )
                                Text(
                                    text = "Plays perfect mathematically sound moves.",
                                    fontSize = 11.sp,
                                    color = secondaryText
                                )
                            }
                        }

                        // Start/Stop Autopilot Button
                        FilledTonalButton(
                            onClick = { viewModel.toggleAiSolver() },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isAiSolving) primaryAccent else primaryAccent.copy(alpha = 0.15f),
                                contentColor = if (isAiSolving) (if (isDark) Color(0xFF0F172A) else Color.White) else primaryAccent
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (isAiSolving) "ON" else "SOLVE",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // Solver Speed Slider Panel
                    if (isAiSolving) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SPEED",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = primaryAccent,
                                modifier = Modifier.padding(end = 10.dp),
                                letterSpacing = 0.5.sp
                            )
                            Slider(
                                value = aiDelayMs.toFloat(),
                                onValueChange = { viewModel.changeAiDelay(it.toLong()) },
                                valueRange = 100f..1000f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = primaryAccent,
                                    activeTrackColor = primaryAccent,
                                    inactiveTrackColor = if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                                )
                            )
                            Text(
                                text = "${aiDelayMs}ms",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = secondaryText,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
            
            ConfettiShower(
                trigger = showConfetti,
                onAnimationFinished = { viewModel.clearConfetti() }
            )
        }
    }
}
}

// ==========================================
// SCORE COMPONENT
// ==========================================
@Composable
fun ScoreCard(title: String, score: Int, modifier: Modifier = Modifier, isDark: Boolean) {
    val primaryAccent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val cardBg = if (isDark) Color(0xFF1E293B).copy(alpha = 0.7f) else Color.White
    val borderCol = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardBg
        ),
        border = BorderStroke(1.dp, borderCol)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = primaryAccent,
                letterSpacing = 1.sp
            )
            Text(
                text = "$score",
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

// ==========================================
// OVERLAY CARDS
// ==========================================
@Composable
fun GameOverlay(
    title: String,
    description: String,
    buttonText: String,
    isDark: Boolean,
    onDismiss: () -> Unit
) {
    val primaryAccent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val borderCol = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = if (isDark) Color(0xFF1E293B) else Color.White,
                    shape = RoundedCornerShape(24.dp)
                )
                .border(2.dp, primaryAccent, shape = RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = "Trophy",
                tint = primaryAccent,
                modifier = Modifier.size(56.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                textAlign = TextAlign.Center,
                letterSpacing = (-0.5).sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = description,
                fontSize = 14.sp,
                color = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = buttonText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = if (isDark) Color(0xFF0F172A) else Color.White
                )
            }
        }
    }
}

// ==========================================
// TILE RENDERING (Warm Terracotta mapping values)
// ==========================================
@Composable
fun GridTile(value: Int, isDark: Boolean, baseColor: Color? = null) {
    // Elegant appearance scaling animation
    var scale by remember { mutableStateOf(0.8f) }
    LaunchedEffect(value) {
        if (value > 0) {
            scale = 0.8f
            delay(10)
            scale = 1.05f
            delay(100)
            scale = 1.0f
        }
    }

    val (bgTile, textTile) = getColorsForValue(value, isDark, baseColor)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .scale(if (value > 0) scale else 1f)
            .clip(RoundedCornerShape(16.dp))
            .background(bgTile)
            .then(
                if (value == 0) Modifier.border(
                    1.dp,
                    if (isDark) Color(0xFF3E2D2A) else Color(0xFFE5D5D1),
                    shape = RoundedCornerShape(16.dp)
                ) else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (value > 0) {
            Text(
                text = "$value",
                color = textTile,
                fontSize = when {
                    value < 100 -> 24.sp
                    value < 1000 -> 20.sp
                    else -> 16.sp
                },
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}

@Composable
fun MiniGridTile(value: Int, isDark: Boolean, baseColor: Color? = null) {
    val (bgTile, textTile) = getColorsForValue(value, isDark, baseColor)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(8.dp))
            .background(bgTile)
            .then(
                if (value == 0) Modifier.border(
                    1.dp,
                    if (isDark) Color(0xFF3E2D2A) else Color(0xFFE5D5D1),
                    shape = RoundedCornerShape(8.dp)
                ) else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (value > 0) {
            Text(
                text = "$value",
                color = textTile,
                fontSize = when {
                    value < 100 -> 12.sp
                    value < 1000 -> 10.sp
                    else -> 8.sp
                },
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

// Dynamic color blender
fun blendColors(color1: Color, color2: Color, ratio: Float): Color {
    val r = color1.red * (1f - ratio) + color2.red * ratio
    val g = color1.green * (1f - ratio) + color2.green * ratio
    val b = color1.blue * (1f - ratio) + color2.blue * ratio
    return Color(r, g, b, 1f)
}

// Generate dynamic terracotta colors matching original theme proportions
fun getColorsForValueDynamic(value: Int, isDark: Boolean, customBaseColor: Color): Pair<Color, Color> {
    val bg = when (value) {
        0 -> if (isDark) blendColors(customBaseColor, Color.Black, 0.90f) else blendColors(customBaseColor, Color.White, 0.95f)
        2 -> if (isDark) blendColors(customBaseColor, Color.Black, 0.80f) else Color.White
        4 -> if (isDark) blendColors(customBaseColor, Color.Black, 0.70f) else blendColors(customBaseColor, Color.White, 0.85f)
        8 -> if (isDark) blendColors(customBaseColor, Color.Black, 0.60f) else blendColors(customBaseColor, Color.White, 0.70f)
        16 -> customBaseColor
        32 -> blendColors(customBaseColor, Color(0xFFFFCC80), 0.20f)
        64 -> blendColors(customBaseColor, Color(0xFFFFB74D), 0.35f)
        128 -> blendColors(customBaseColor, Color.Black, 0.40f)
        256 -> blendColors(customBaseColor, Color.White, 0.90f)
        512 -> blendColors(customBaseColor, Color(0xFFFF8A65), 0.30f)
        1024 -> blendColors(customBaseColor, Color.Black, 0.80f)
        2048 -> blendColors(customBaseColor, Color(0xFFFFD54F), 0.40f)
        else -> blendColors(customBaseColor, Color.Black, 0.60f)
    }

    val text = when (value) {
        0 -> Color.Transparent
        2 -> if (isDark) Color.White else blendColors(customBaseColor, Color.Black, 0.85f)
        4 -> if (isDark) Color.White else blendColors(customBaseColor, Color.Black, 0.80f)
        8 -> if (isDark) Color.White else blendColors(customBaseColor, Color.Black, 0.80f)
        16 -> Color.White
        32 -> Color.White
        64 -> Color.White
        128 -> Color.White
        256 -> blendColors(customBaseColor, Color.Black, 0.80f)
        512 -> Color.White
        1024 -> Color.White
        2048 -> Color.White
        else -> Color.White
    }

    return Pair(bg, text)
}

// Custom terracotta thematic map for tiles values
fun getColorsForValue(value: Int, isDark: Boolean, customBaseColor: Color? = null): Pair<Color, Color> {
    if (customBaseColor != null) {
        return getColorsForValueDynamic(value, isDark, customBaseColor)
    }
    return when (value) {
        0 -> Pair(if (isDark) Color(0xFF1E293B).copy(alpha = 0.5f) else Color(0xFFF1F5F9), Color.Transparent)
        2 -> Pair(Color(0xFF38BDF8), Color(0xFF0F172A))
        4 -> Pair(Color(0xFF22C55E), Color(0xFF0F172A))
        8 -> Pair(Color(0xFFEAB308), Color(0xFF0F172A))
        16 -> Pair(Color(0xFFF97316), Color.White)
        32 -> Pair(Color(0xFFEF4444), Color.White)
        64 -> Pair(Color(0xFFEC4899), Color.White)
        128 -> Pair(Color(0xFF8B5CF6), Color.White)
        256 -> Pair(Color(0xFF6366F1), Color.White)
        512 -> Pair(Color(0xFF14B8A6), Color.White)
        1024 -> Pair(Color(0xFFF59E0B), Color.White)
        2048 -> Pair(Color(0xFFFACC15), Color(0xFF0F172A))
        else -> Pair(Color(0xFF4F46E5), Color.White)
    }
}

// ==========================================
// LEADERBOARD SCREEN
// ==========================================
@Composable
fun LeaderboardScreen(viewModel: GameViewModel) {
    val leaderboardEntries by viewModel.leaderboardEntries.collectAsState()
    val isDark by viewModel.isDarkTheme.collectAsState()

    val primaryAccent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val secondaryAccent = if (isDark) Color(0xFF6366F1) else Color(0xFF4F46E5)
    val borderCol = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val cardBg = if (isDark) Color(0xFF1E293B).copy(alpha = 0.75f) else Color.White
    val secondaryText = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = { 
                    Text(
                        text = "Arena Leaderboard", 
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                        letterSpacing = (-0.5).sp
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.setScreen(Screen.MAP) }) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = "Back to map",
                            tint = primaryAccent,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        containerColor = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp)
        ) {
            // Elegant Trophy Gradient Card (Linear/SaaS inspired banner)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.Transparent
                ),
                border = BorderStroke(1.dp, borderCol)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(secondaryAccent, Color(0xFF8B5CF6))
                            )
                        )
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = "Leaderboard Logo",
                        tint = Color.White,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Grand Standings",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            letterSpacing = (-0.5).sp
                        )
                        Text(
                            text = "Synced in real-time to the cloud database.",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Standings section heading
            Text(
                text = "STANDINGS RANKINGS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = primaryAccent,
                modifier = Modifier.padding(bottom = 12.dp),
                letterSpacing = 0.5.sp
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(leaderboardEntries) { index, entry ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = cardBg
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (index == 0) primaryAccent.copy(alpha = 0.4f) else borderCol
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Rank Number badge
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (index) {
                                            0 -> primaryAccent
                                            1 -> primaryAccent.copy(alpha = 0.25f)
                                            2 -> primaryAccent.copy(alpha = 0.12f)
                                            else -> if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = when (index) {
                                        0 -> if (isDark) Color(0xFF0F172A) else Color.White
                                        else -> primaryAccent
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.username,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                                )
                                Text(
                                    text = "Max Tile: ${entry.highTile}  •  ${entry.date}",
                                    fontSize = 11.sp,
                                    color = secondaryText
                                )
                            }

                            Text(
                                text = "${entry.score}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = primaryAccent,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Modifier.bounceClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "bounce"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = onClick
        )
}

object SoundEngine {
    private val executor = Executors.newCachedThreadPool()
    private const val SAMPLE_RATE = 22050

    fun playMove() {
        executor.execute {
            try {
                val durationMs = 80
                val numSamples = (SAMPLE_RATE * durationMs) / 1000
                val samples = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val progress = i.toDouble() / numSamples
                    val phase = 2.0 * PI * (350.0 * t + 0.5 * 200.0 * (t * t / (durationMs / 1000.0)))
                    val envelope = if (progress > 0.8) (1.0 - progress) / 0.2 else 1.0
                    samples[i] = (sin(phase) * 32767.0 * 0.15 * envelope).toInt().toShort()
                }
                playSamples(samples)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun playMerge() {
        executor.execute {
            try {
                val durationMs = 150
                val numSamples = (SAMPLE_RATE * durationMs) / 1000
                val samples = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val progress = i.toDouble() / numSamples
                    val freq = if (progress < 0.4) 523.25 else 659.25
                    val phase = 2.0 * PI * freq * t
                    val envelope = when {
                        progress < 0.15 -> progress / 0.15
                        progress > 0.7 -> (1.0 - progress) / 0.3
                        else -> 1.0
                    }
                    samples[i] = (sin(phase) * 32767.0 * 0.25 * envelope).toInt().toShort()
                }
                playSamples(samples)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun playGameOver() {
        executor.execute {
            try {
                val durationMs = 450
                val numSamples = (SAMPLE_RATE * durationMs) / 1000
                val samples = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val progress = i.toDouble() / numSamples
                    val freq = when {
                        progress < 0.33 -> 392.00
                        progress < 0.66 -> 311.13
                        else -> 261.63
                    }
                    val phase = 2.0 * PI * freq * t
                    val envelope = 1.0 - progress
                    samples[i] = (sin(phase) * 32767.0 * 0.3 * envelope).toInt().toShort()
                }
                playSamples(samples)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun playVictory() {
        executor.execute {
            try {
                val durationMs = 600
                val numSamples = (SAMPLE_RATE * durationMs) / 1000
                val samples = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val progress = i.toDouble() / numSamples
                    val freq = when {
                        progress < 0.25 -> 523.25
                        progress < 0.50 -> 659.25
                        progress < 0.75 -> 783.99
                        else -> 1046.50
                    }
                    val phase = 2.0 * PI * freq * t
                    val envelope = if (progress > 0.8) (1.0 - progress) / 0.2 else 1.0
                    samples[i] = (sin(phase) * 32767.0 * 0.2 * envelope).toInt().toShort()
                }
                playSamples(samples)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun playSamples(samples: ShortArray) {
        val minBufferSize = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(samples.size * 2, minBufferSize)
        
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            
        audioTrack.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        audioTrack.play()
        
        val durationMs = (samples.size * 1000L) / SAMPLE_RATE
        Thread.sleep(durationMs + 50L)
        audioTrack.stop()
        audioTrack.release()
    }
}

data class ConfettiParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val color: Color,
    val size: Float,
    val shape: ParticleShape,
    var rotation: Float,
    var rotationSpeed: Float,
    var alpha: Float = 1.0f
)

enum class ParticleShape {
    CIRCLE, SQUARE, TRIANGLE
}

@Composable
fun ConfettiShower(
    trigger: Boolean,
    onAnimationFinished: () -> Unit
) {
    if (!trigger) return

    val particles = remember { mutableStateListOf<ConfettiParticle>() }
    val colors = listOf(
        Color(0xFFFFC107), // Gold
        Color(0xFFFF5722), // Deep Orange
        Color(0xFFE91E63), // Pink
        Color(0xFF4CAF50), // Lime Green
        Color(0xFF00BCD4), // Cyan
        Color(0xFF9C27B0), // Purple
        Color(0xFF3F51B5), // Indigo
        Color(0xFFFFEB3B)  // Yellow
    )

    var width by remember { mutableStateOf(0f) }
    var height by remember { mutableStateOf(0f) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(trigger, width, height) {
        if (width > 0f && height > 0f && !initialized) {
            val random = java.util.Random()
            // Spawn particles from both bottom-left and bottom-right as dramatic dual cannons!
            for (i in 0 until 140) {
                val isLeft = i % 2 == 0
                val startX = if (isLeft) 0f else width
                val startY = height - 100f
                
                // Shoot upward and towards center
                val angle = if (isLeft) {
                    // Angle between -30 and -75 degrees (shooting up and right)
                    -(35f + random.nextFloat() * 45f) * (Math.PI / 180f)
                } else {
                    // Angle between -105 and -150 degrees (shooting up and left)
                    -(100f + random.nextFloat() * 45f) * (Math.PI / 180f)
                }
                
                val speed = 25f + random.nextFloat() * 30f
                val vx = (Math.cos(angle) * speed).toFloat()
                val vy = (Math.sin(angle) * speed).toFloat()
                
                particles.add(
                    ConfettiParticle(
                        x = startX,
                        y = startY,
                        vx = vx,
                        vy = vy,
                        color = colors.random(),
                        size = 15f + random.nextFloat() * 25f,
                        shape = ParticleShape.values().random(),
                        rotation = random.nextFloat() * 360f,
                        rotationSpeed = -8f + random.nextFloat() * 16f
                    )
                )
            }
            initialized = true

            val startTime = System.currentTimeMillis()
            val duration = 2500L
            while (System.currentTimeMillis() - startTime < duration) {
                val elapsed = System.currentTimeMillis() - startTime
                val alphaProgress = if (elapsed > 1800L) {
                    1.0f - (elapsed - 1800L).toFloat() / 700L
                } else {
                    1.0f
                }

                for (p in particles) {
                    p.x += p.vx
                    p.y += p.vy
                    p.vy += 0.8f // Gravity
                    p.vx *= 0.97f // Air resistance / friction
                    p.rotation += p.rotationSpeed
                    p.alpha = alphaProgress.coerceIn(0f, 1f)
                }
                kotlinx.coroutines.delay(16)
            }
            initialized = false
            particles.clear()
            onAnimationFinished()
        }
    }

    // Active rendering frame ticker to force recompositions on each frame
    var frameTick by remember { mutableStateOf(0) }
    LaunchedEffect(trigger) {
        while (true) {
            withFrameMillis {
                frameTick++
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val canvasWidth = this.size.width
        val canvasHeight = this.size.height
        if (canvasWidth != width || canvasHeight != height) {
            width = canvasWidth
            height = canvasHeight
        }

        // Trick to ensure drawing triggers on frameTick changes
        val _tick = frameTick

        particles.forEach { p ->
            drawContext.canvas.save()
            drawContext.canvas.translate(p.x, p.y)
            drawContext.canvas.rotate(p.rotation)
            
            val pColor = p.color.copy(alpha = p.alpha)
            val halfSize = p.size / 2f
            
            when (p.shape) {
                ParticleShape.CIRCLE -> {
                    drawCircle(
                        color = pColor,
                        radius = halfSize,
                        center = Offset.Zero
                    )
                }
                ParticleShape.SQUARE -> {
                    drawRect(
                        color = pColor,
                        topLeft = Offset(-halfSize, -halfSize),
                        size = Size(p.size, p.size)
                    )
                }
                ParticleShape.TRIANGLE -> {
                    val path = Path().apply {
                        moveTo(0f, -halfSize)
                        lineTo(-halfSize, halfSize)
                        lineTo(halfSize, halfSize)
                        close()
                    }
                    drawPath(path, color = pColor)
                }
            }
            drawContext.canvas.restore()
        }
    }
}
