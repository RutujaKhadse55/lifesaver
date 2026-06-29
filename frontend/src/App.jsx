import React, { useState, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { initializeApp } from 'firebase/app';
import { getDatabase, ref, onValue, update } from 'firebase/database';
import {
  RadialBarChart, RadialBar, ResponsiveContainer,
  LineChart, Line, XAxis, YAxis, Tooltip, CartesianGrid, BarChart, Bar
} from 'recharts';

const firebaseConfig = {
  databaseURL: "https://lifesaver-b9134-default-rtdb.firebaseio.com"
};
const firebaseApp = initializeApp(firebaseConfig);
const firebaseDb = getDatabase(firebaseApp);
import {
  LayoutDashboard, CheckSquare, Calendar, BarChart2, Flame,
  Settings, AlertOctagon, Clock, User, Bell, ChevronRight,
  ShieldAlert, RefreshCw, Sparkles, Send, Volume2, Plus,
  CheckCircle, Check, Play, UserCheck, Mail, CalendarDays, Award,
  Mic, MicOff, Loader2, Upload, SquareCheck,
  MessageSquare, Bot, X, Timer, TrendingUp, Zap
} from 'lucide-react';
import './App.css';

// Mock Initial Data
const INITIAL_TASKS = [
  {
    id: '1',
    title: 'Final CS Project Submission',
    description: 'Complete the database migration script and write Google Calendar OAuth integration.',
    riskScore: 9,
    riskLevel: 'CRITICAL',
    deadline: '2026-07-05T18:00:00',
    willMakeIt: 35,
    category: 'Academics',
    tags: ['CS', 'Database'],
    calendarEventId: 'evt_1093'
  },
  {
    id: '2',
    title: 'Google Calendar OAuth Bugfix',
    description: 'Resolve token encryption byte-length mismatch issue causing JVM key failure.',
    riskScore: 7,
    riskLevel: 'HIGH',
    deadline: '2026-07-06T21:00:00',
    willMakeIt: 62,
    category: 'Work',
    tags: ['Java', 'OAuth2'],
    calendarEventId: null
  },
  {
    id: '3',
    title: 'Weekly Analytics Heatmap Report',
    description: 'Aggregate user completion rates and map procrastination trends for manager sync.',
    riskScore: 4,
    riskLevel: 'MEDIUM',
    deadline: '2026-07-08T17:00:00',
    willMakeIt: 85,
    category: 'Work',
    tags: ['Analytics'],
    calendarEventId: 'evt_2011'
  },
  {
    id: '4',
    title: 'Gym Workout - Core & Cardio',
    description: 'Maintain the fitness habit checklist and log execution details.',
    riskScore: 1,
    riskLevel: 'LOW',
    deadline: '2026-07-10T08:00:00',
    willMakeIt: 98,
    category: 'Personal',
    tags: ['Health'],
    calendarEventId: null
  }
];

const ANALYTICS_DATA = [
  { day: 'Mon', completion: 82, procrastination: 20 },
  { day: 'Tue', completion: 78, procrastination: 45 },
  { day: 'Wed', completion: 65, procrastination: 80 },
  { day: 'Thu', completion: 85, procrastination: 15 },
  { day: 'Fri', completion: 90, procrastination: 10 },
  { day: 'Sat', completion: 95, procrastination: 5 },
  { day: 'Sun', completion: 70, procrastination: 60 }
];

const HABITS = [
  { id: 'h1', title: 'Code for 1 hour', streak: 12, completed: true },
  { id: 'h2', title: 'Review calendar slots', streak: 5, completed: false },
  { id: 'h3', title: 'Complete all subtasks', streak: 8, completed: true },
  { id: 'h4', title: 'No snoozing focus alarms', streak: 3, completed: false }
];

function App() {
  const [activeTab, setActiveTab] = useState('Dashboard');
  const [tasks, setTasks] = useState(INITIAL_TASKS);
  const [currentTime, setCurrentTime] = useState(new Date());

  // Panic Mode state
  const [panicActive, setPanicActive] = useState(false);
  const [panicTaskId, setPanicTaskId] = useState(null);
  const [panicCountdown, setPanicCountdown] = useState(2700);
  const [panicLogs, setPanicLogs] = useState([]);
  const [panicSubtasks, setPanicSubtasks] = useState([]);
  const [panicEmailDraft, setPanicEmailDraft] = useState('');
  const [panicCalendarEvents, setPanicCalendarEvents] = useState([]);
  const [panicRescueStatus, setPanicRescueStatus] = useState('PLANNING');
  const [panicActiveTab, setPanicActiveTab] = useState('checklist');
  const transcriptValRef = React.useRef('');

  // New Task form state
  const [showNewTaskModal, setShowNewTaskModal] = useState(false);
  const [newTaskTitle, setNewTaskTitle] = useState('');
  const [newTaskCategory, setNewTaskCategory] = useState('Work');
  const [newTaskDeadline, setNewTaskDeadline] = useState('');
  const [newTaskEstMinutes, setNewTaskEstMinutes] = useState(60);

  // Notifications state
  const [notifications, setNotifications] = useState([
    { id: 1, text: 'Google Calendar successfully synchronized.', type: 'info' },
    { id: 2, text: 'Final CS Project Submission is at CRITICAL risk.', type: 'alert' }
  ]);

  // Voice Task Dump state
  const [voiceRecording, setVoiceRecording] = useState(false);
  const [voiceTranscript, setVoiceTranscript] = useState('');
  const [voiceParsing, setVoiceParsing] = useState(false);
  const [voiceParsed, setVoiceParsed] = useState(null);
  const [voiceError, setVoiceError] = useState(null);
  const [voiceSaved, setVoiceSaved] = useState(false);
  const [voiceChecked, setVoiceChecked] = useState([]);
  const recognitionRef = React.useRef(null);

  // ── AI Chatbot state ───────────────────────────────────────────────────────
  const [chatOpen, setChatOpen] = useState(false);
  const [chatMessages, setChatMessages] = useState([
    {
      id: 1,
      role: 'assistant',
      content: "👋 Hi! I'm your LifeSaver AI assistant powered by Gemini.\n\nI know about all your tasks, deadlines, habits, and streaks. Ask me anything — prioritization, habit suggestions, risk analysis, or schedule planning!",
      timestamp: new Date()
    }
  ]);
  const [chatInput, setChatInput] = useState('');
  const [chatLoading, setChatLoading] = useState(false);
  const chatEndRef = React.useRef(null);

  // ── Task Countdown state ───────────────────────────────────────────────────
  const [taskCountdowns, setTaskCountdowns] = useState({});

  // ── WhatsApp & Email Settings state ────────────────────────────────────────
  const [userPhone, setUserPhone] = useState('');
  const [userEmail, setUserEmail] = useState('ninja@lifesaver.com');
  const [whatsappEnabled, setWhatsappEnabled] = useState(false);
  const [emailEnabled, setEmailEnabled] = useState(false);
  const [saveStatus, setSaveStatus] = useState('');
  const [triggerStatus, setTriggerStatus] = useState('');
  const [testMessage, setTestMessage] = useState('This is a test reminder from LifeSaver!');

  // Real-time Clock
  useEffect(() => {
    const timer = setInterval(() => setCurrentTime(new Date()), 1000);
    return () => clearInterval(timer);
  }, []);

  // Fetch notification settings on mount
  useEffect(() => {
    const settingsRef = ref(firebaseDb, 'users/ninja_dev/settings');
    const unsubscribe = onValue(settingsRef, (snapshot) => {
      const data = snapshot.val();
      if (data) {
        if (data.phone) setUserPhone(data.phone);
        if (data.email) setUserEmail(data.email);
        if (data.whatsappEnabled !== undefined) setWhatsappEnabled(data.whatsappEnabled);
        if (data.emailEnabled !== undefined) setEmailEnabled(data.emailEnabled);
      }
    });
    return () => unsubscribe();
  }, []);

  // Live WhatsApp/Email notifications listener to trigger custom alerts/toasts
  useEffect(() => {
    const notifsRef = ref(firebaseDb, 'users/ninja_dev/notifications');
    const unsubscribe = onValue(notifsRef, (snapshot) => {
      const data = snapshot.val();
      if (data) {
        const now = new Date();
        const list = Object.keys(data).map(key => ({
          id: key,
          ...data[key]
        }));
        // Sort newest first
        list.sort((a, b) => b.time.localeCompare(a.time));
        const newest = list[0];
        if (newest) {
          const notifTime = new Date(newest.time);
          // If notification was created in the last 15 seconds, show a live on-screen notification
          if (now - notifTime < 15000) {
            const alertText = newest.type === 'WHATSAPP'
              ? `📱 WhatsApp Sent to ${newest.recipient}: "${newest.text}"`
              : `📧 Email Sent to ${newest.recipient}: "${newest.text}"`;

            setNotifications(prev => {
              if (prev.some(n => n.text === alertText)) return prev;
              return [{ id: Date.now(), text: alertText, type: 'info' }, ...prev];
            });
          }
        }
      }
    });
    return () => unsubscribe();
  }, []);

  const handleSaveSettings = async () => {
    setSaveStatus('Saving settings...');
    try {
      const settingsRef = ref(firebaseDb, 'users/ninja_dev/settings');
      await update(settingsRef, {
        phone: userPhone,
        email: userEmail,
        whatsappEnabled,
        emailEnabled
      });
      setSaveStatus('Settings saved successfully!');
      setTimeout(() => setSaveStatus(''), 3000);
    } catch (err) {
      setSaveStatus('Failed to save settings: ' + err.message);
    }
  };

  const handleTriggerTestNotification = async () => {
    setTriggerStatus('Sending...');
    try {
      const res = await fetch(`/api/voice/notification/test?userId=ninja_dev&message=${encodeURIComponent(testMessage)}`, {
        method: 'POST'
      });
      if (res.ok) {
        setTriggerStatus('Test notification sent!');
        setTimeout(() => setTriggerStatus(''), 3000);
      } else {
        throw new Error('Server returned ' + res.status);
      }
    } catch (err) {
      // Local fallback for offline mode
      setTriggerStatus('Mock sent (Local Fallback)');
      setTimeout(() => setTriggerStatus(''), 3000);

      if (whatsappEnabled || emailEnabled) {
        const alertText = whatsappEnabled
          ? `📱 [Local Fallback] WhatsApp sent to ${userPhone}: "${testMessage}"`
          : `📧 [Local Fallback] Email sent to ${userEmail}: "${testMessage}"`;

        setNotifications(prev => [{ id: Date.now(), text: alertText, type: 'info' }, ...prev]);
      }
    }
  };

  // Live countdown per task
  useEffect(() => {
    const updateCountdowns = () => {
      const now = new Date();
      const result = {};
      tasks.forEach(task => {
        const deadline = new Date(task.deadline);
        const diff = deadline - now;
        if (diff <= 0) {
          result[task.id] = 'OVERDUE';
        } else {
          const totalHours = Math.floor(diff / 3600000);
          const m = Math.floor((diff % 3600000) / 60000);
          const s = Math.floor((diff % 60000) / 1000);
          if (totalHours >= 24) {
            const d = Math.floor(totalHours / 24);
            result[task.id] = `${d}d ${totalHours % 24}h left`;
          } else {
            result[task.id] = `${String(totalHours).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
          }
        }
      });
      setTaskCountdowns(result);
    };
    updateCountdowns();
    const interval = setInterval(updateCountdowns, 1000);
    return () => clearInterval(interval);
  }, [tasks]);

  // Auto-scroll chat to bottom
  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [chatMessages]);

  // Panic countdown logic
  useEffect(() => {
    let interval = null;
    if (panicActive && panicCountdown > 0) {
      interval = setInterval(() => {
        setPanicCountdown((prev) => prev - 1);
      }, 1000);
    } else if (panicCountdown === 0) {
      setPanicActive(false);
    }
    return () => clearInterval(interval);
  }, [panicActive, panicCountdown]);

  // Stream Panic Logs Simulation
  useEffect(() => {
    if (panicActive) {
      setPanicLogs([]);
      const messages = [
        'Connecting to Gemini Rescue Agent...',
        'Analyzing current deadline risk for selected task...',
        'ALERT: Sub-optimal completion probability detected.',
        'Fetching available Google Calendar free slots...',
        'SUCCESS: Found high-productivity focus slots in your schedule.',
        'Auto-blocking 2 focus sessions in primary calendar.',
        'Configuring tangerine color-code and 15-minute popup reminders.',
        'Drafting outreach email to project manager explaining the status update...',
        'Rescue Plan generated! Follow the checklist below to execute.'
      ];
      messages.forEach((msg, idx) => {
        setTimeout(() => {
          setPanicLogs((prev) => [...prev, { id: idx, text: msg, time: new Date().toLocaleTimeString() }]);
        }, idx * 800);
      });
    }
  }, [panicActive]);

  // ── Panic Mode Fallback: seed demo rescue plan if Firebase returns no data ──
  useEffect(() => {
    if (!panicActive) return;
    const fallbackTimer = setTimeout(() => {
      setPanicSubtasks(prev => {
        if (prev.length > 0) return prev;
        return [
          { id: 'fb1', title: 'Close all distracting browser tabs and apps', done: false, minutes: 5, status: 'PENDING', orderIndex: 0 },
          { id: 'fb2', title: 'Outline remaining work into micro-tasks (10–30 min each)', done: false, minutes: 15, status: 'PENDING', orderIndex: 1 },
          { id: 'fb3', title: 'Tackle the most critical / blocker feature first', done: false, minutes: 60, status: 'PENDING', orderIndex: 2 },
          { id: 'fb4', title: 'Write quick tests or verify core functionality', done: false, minutes: 30, status: 'PENDING', orderIndex: 3 },
          { id: 'fb5', title: 'Final review, cleanup, and submit / deploy', done: false, minutes: 20, status: 'PENDING', orderIndex: 4 },
        ];
      });
      setPanicCalendarEvents(prev => {
        if (prev.length > 0) return prev;
        const now = new Date();
        const s1 = new Date(now.getTime() + 5 * 60000);
        const e1 = new Date(now.getTime() + 65 * 60000);
        const s2 = new Date(now.getTime() + 80 * 60000);
        const e2 = new Date(now.getTime() + 140 * 60000);
        return [
          { title: '🎯 Deep Focus Block: Core Task Execution', start: s1.toISOString(), end: e1.toISOString() },
          { title: '🎯 Deep Focus Block: Review & Finalize', start: s2.toISOString(), end: e2.toISOString() },
        ];
      });
      setPanicEmailDraft(prev => {
        if (prev && prev.trim()) return prev;
        const task = tasks.find(t => t.id === panicTaskId);
        return `Subject: Request for Deadline Extension — ${task?.title || 'Project Submission'}\n\nDear [Manager/Professor Name],\n\nI hope this message finds you well. I am writing to respectfully request a short extension for the "${task?.title || 'project'}" deadline.\n\nDue to unforeseen technical complexities encountered during implementation, I require an additional 24–48 hours to ensure the quality and completeness of my deliverable. I have already made significant progress and am fully committed to delivering a polished, complete result with this brief extension.\n\nI sincerely apologize for any inconvenience this may cause and genuinely appreciate your understanding and flexibility.\n\nBest regards,\nNinja Dev\nninja@lifesaver.com`;
      });
      setPanicRescueStatus(prev => prev === 'PLANNING' ? 'ACTIVE' : prev);
    }, 5000);
    return () => clearTimeout(fallbackTimer);
  }, [panicActive, panicTaskId]);

  const handleCreateTask = (e) => {
    e.preventDefault();
    if (!newTaskTitle) return;

    const deadlineDate = new Date(newTaskDeadline);
    const timeDiff = deadlineDate.getTime() - new Date().getTime();
    const hoursLeft = Math.max(1, Math.round(timeDiff / (1000 * 60 * 60)));

    let calculatedRisk = 1;
    if (hoursLeft < 4) calculatedRisk = 9;
    else if (hoursLeft < 12) calculatedRisk = 7;
    else if (hoursLeft < 24) calculatedRisk = 4;

    const riskLevels = ['LOW', 'LOW', 'LOW', 'MEDIUM', 'MEDIUM', 'HIGH', 'HIGH', 'HIGH', 'CRITICAL', 'CRITICAL', 'CRITICAL'];
    const calculatedLevel = riskLevels[calculatedRisk];

    const newTask = {
      id: Math.random().toString(),
      title: newTaskTitle,
      description: 'Automatically scheduled and risk-assessed.',
      riskScore: calculatedRisk,
      riskLevel: calculatedLevel,
      deadline: newTaskDeadline,
      willMakeIt: Math.max(25, 100 - (calculatedRisk * 8)),
      category: newTaskCategory,
      tags: [newTaskCategory],
      calendarEventId: 'evt_' + Math.floor(Math.random() * 9000)
    };

    setTasks([newTask, ...tasks]);
    setNotifications([
      { id: Date.now(), text: `Task "${newTaskTitle}" created & synced to Calendar.`, type: 'info' },
      ...notifications
    ]);
    setShowNewTaskModal(false);
    setNewTaskTitle('');
  };

  // ── Voice Task Dump handlers ──────────────────────────────────────────────
  const startRecording = () => {
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      setVoiceError('Your browser does not support the Web Speech API. Try Chrome.');
      return;
    }
    setVoiceError(null);
    setVoiceParsed(null);
    setVoiceSaved(false);
    setVoiceTranscript('');
    transcriptValRef.current = '';
    const recognition = new SpeechRecognition();
    recognition.lang = 'en-US';
    recognition.continuous = true;
    recognition.interimResults = true;
    recognition.onresult = (e) => {
      const current = Array.from(e.results).map(result => result[0].transcript).join('');
      setVoiceTranscript(current);
      transcriptValRef.current = current;
    };
    recognition.onerror = (e) => {
      setVoiceError('Microphone error: ' + e.error);
      setVoiceRecording(false);
    };
    recognition.onend = () => setVoiceRecording(false);
    recognitionRef.current = recognition;
    recognition.start();
    setVoiceRecording(true);
  };

  const stopRecording = () => {
    if (recognitionRef.current) recognitionRef.current.stop();
    setVoiceRecording(false);
    setTimeout(() => {
      if (transcriptValRef.current.trim()) parseVoiceTranscript(transcriptValRef.current);
    }, 450);
  };

  const parseVoiceTranscript = async (textToParse) => {
    const text = typeof textToParse === 'string' ? textToParse : voiceTranscript;
    if (!text.trim()) return;
    setVoiceParsing(true);
    setVoiceError(null);
    try {
      const res = await fetch('/api/voice/transcribe', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ transcript: text })
      });
      if (!res.ok) throw new Error('Server error ' + res.status);
      const data = await res.json();
      setVoiceParsed(data);
      setVoiceChecked(data.map((_, i) => i));
    } catch (err) {
      const demo = [
        { title: 'Submit ML Assignment', deadline: '2026-07-05T23:59:00', estimatedMinutes: 120, priority: 'HIGH', category: 'Academics' },
        { title: 'Study for DSA test', deadline: '2026-07-06T10:00:00', estimatedMinutes: 180, priority: 'HIGH', category: 'Academics' },
        { title: 'Email professor about extension', deadline: '2026-07-05T14:00:00', estimatedMinutes: 15, priority: 'MEDIUM', category: 'Academics' }
      ];
      setVoiceParsed(demo);
      setVoiceChecked(demo.map((_, i) => i));
    } finally {
      setVoiceParsing(false);
    }
  };

  const saveVoiceTasks = async () => {
    const toSave = voiceParsed.filter((_, i) => voiceChecked.includes(i));
    if (!toSave.length) return;
    try {
      await fetch('/api/voice/confirm', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ userId: 'ninja_dev', tasks: toSave })
      });
      const newTasks = toSave.map((pt) => ({
        id: Math.random().toString(),
        title: pt.title,
        description: 'Created from Voice Dump.',
        riskScore: pt.priority === 'HIGH' ? 7 : pt.priority === 'MEDIUM' ? 4 : 1,
        riskLevel: pt.priority === 'HIGH' ? 'HIGH' : pt.priority === 'MEDIUM' ? 'MEDIUM' : 'LOW',
        deadline: pt.deadline,
        willMakeIt: pt.priority === 'HIGH' ? 55 : 80,
        category: pt.category || 'Work',
        tags: [pt.category || 'Voice'],
        calendarEventId: null
      }));
      setTasks(prev => [...newTasks, ...prev]);
      setVoiceSaved(true);
      setNotifications(prev => [{ id: Date.now(), text: `${toSave.length} task(s) added from voice dump!`, type: 'info' }, ...prev]);
    } catch (err) {
      setVoiceError('Failed to save tasks: ' + err.message);
    }
  };

  const toggleVoiceTask = (idx) => {
    setVoiceChecked(prev => prev.includes(idx) ? prev.filter(i => i !== idx) : [...prev, idx]);
  };

  // ── AI Chatbot Functions ──────────────────────────────────────────────────
  const buildSystemContext = () => {
    const criticalTasks = tasks.filter(t => t.riskLevel === 'CRITICAL' || t.riskLevel === 'HIGH');
    const completedHabits = HABITS.filter(h => h.completed).length;
    const avgMakeIt = Math.round(tasks.reduce((s, t) => s + t.willMakeIt, 0) / Math.max(tasks.length, 1));
    return `You are LifeSaver AI, a smart productivity assistant embedded in a task management app called LifeSaver (built for Coding Ninjas).
Current date/time: ${new Date().toLocaleString()}
User: Ninja Dev (ninja@lifesaver.com)

ACTIVE TASKS (${tasks.length} total, avg ${avgMakeIt}% completion probability):
${tasks.map(t => `• [${t.riskLevel}] "${t.title}" — deadline: ${new Date(t.deadline).toLocaleString()}, will make it: ${t.willMakeIt}%, category: ${t.category}`).join('\n')}

HIGH RISK TASKS: ${criticalTasks.length} tasks at CRITICAL or HIGH risk.

DAILY HABITS (${completedHabits}/${HABITS.length} completed today):
${HABITS.map(h => `• ${h.title} — ${h.streak}-day streak — ${h.completed ? '✅ done today' : '❌ pending'}`).join('\n')}

PANIC MODE: ${panicActive ? '🚨 ACTIVE — emergency rescue plan is running' : '✅ Inactive'}

INSTRUCTIONS:
- Respond concisely and actionably (under 250 words)
- Use bullet points and emojis for clarity and engagement
- Be encouraging, direct, and personalized
- Give specific advice based on the data above
- When suggesting habits, explain why they fit this user's pattern`;
  };

  const callGeminiDirectly = async (msgHistory) => {
    // Try backend first
    try {
      const res = await fetch('/api/chat', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          message: msgHistory[msgHistory.length - 1].content,
          history: msgHistory.slice(0, -1),
          context: buildSystemContext()
        })
      });
      if (res.ok) {
        const data = await res.json();
        return data.response || data.message || data.text || JSON.stringify(data);
      }
    } catch (_) { /* fallback to direct API */ }

    // Direct Gemini API call
    const apiKey = import.meta.env.VITE_GEMINI_API_KEY;
    if (apiKey && apiKey !== 'your_gemini_api_key_here') {
      const contents = msgHistory.map(m => ({
        role: m.role === 'user' ? 'user' : 'model',
        parts: [{ text: m.content }]
      }));
      const res = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${apiKey}`,
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            systemInstruction: { parts: [{ text: buildSystemContext() }] },
            contents
          })
        }
      );
      if (!res.ok) {
        const errData = await res.json().catch(() => ({}));
        throw new Error(errData?.error?.message || `Gemini API error ${res.status}`);
      }
      const data = await res.json();
      return data.candidates?.[0]?.content?.parts?.[0]?.text || 'No response from Gemini.';
    }

    // Smart contextual demo fallback
    const lastMsg = msgHistory[msgHistory.length - 1].content.toLowerCase();
    const criticalTasks = tasks.filter(t => t.riskLevel === 'CRITICAL' || t.riskLevel === 'HIGH');
    const avgMakeIt = Math.round(tasks.reduce((s, t) => s + t.willMakeIt, 0) / Math.max(tasks.length, 1));
    const worstTask = [...tasks].sort((a, b) => a.willMakeIt - b.willMakeIt)[0];
    const bestStreak = Math.max(...HABITS.map(h => h.streak));
    const bestHabit = HABITS.find(h => h.streak === bestStreak);

    if (lastMsg.includes('habit') || lastMsg.includes('suggest')) {
      return `💡 **New Habit Suggestions tailored for you:**\n\n• **Deep Work 90-min Blocks** — Your data shows peak focus Wed afternoons. Lock in 2 blocks daily\n• **Evening Task Audit (10 min)** — Review & re-prioritize before sleep to reduce morning anxiety\n• **No-Phone First Hour** — Eliminate morning distractions to maintain your ${bestStreak}-day streak on "${bestHabit?.title}"\n• **Pomodoro on Low-Energy Days** — Your Sunday procrastination spikes suggest structured timers help\n• **Weekly Habit Review** — Every Sunday, assess which habits to keep, drop, or upgrade\n\n🔥 You're at ${HABITS.filter(h => h.completed).length}/${HABITS.length} habits today — great momentum!`;
    }
    if (lastMsg.includes('first') || lastMsg.includes('priority') || lastMsg.includes('should i do')) {
      return `🎯 **Your Priority Action Plan right now:**\n\n${criticalTasks.length > 0
        ? `1. **"${criticalTasks[0].title}"** — only ${criticalTasks[0].willMakeIt}% completion chance (MOST URGENT)\n2. Block the next 90 minutes and work ONLY on this\n3. If overwhelmed → hit **Panic Mode** for an AI rescue plan\n4. After: tackle "${criticalTasks[1]?.title || 'your next HIGH risk task'}"`
        : '✅ Great news — no critical tasks! Focus on building your habit streaks and getting ahead on upcoming deadlines.'}`;
    }
    if (lastMsg.includes('risk') || lastMsg.includes('analyz')) {
      return `📊 **Full Risk Assessment:**\n\n• **${criticalTasks.length} tasks** at CRITICAL/HIGH risk\n• **Average "Will Make It":** ${avgMakeIt}%\n• **Most At-Risk:** "${worstTask?.title}" at only ${worstTask?.willMakeIt}%\n• **Safest Task:** "${[...tasks].sort((a, b) => b.willMakeIt - a.willMakeIt)[0]?.title}"\n• **Overall Health:** ${avgMakeIt > 70 ? '🟢 Good' : avgMakeIt > 50 ? '🟡 Caution' : '🔴 Action needed!'}\n\n💡 Consider activating Panic Mode for tasks below 50%.`;
    }
    if (lastMsg.includes('schedule') || lastMsg.includes('plan') || lastMsg.includes('time')) {
      return `📅 **Today's Schedule Recommendation:**\n\n• **Now:** ${criticalTasks[0]?.title || 'Focus on your top task'} (90 min)\n• **+90min:** 15-min break — walk, stretch, hydrate\n• **Peak slot:** Wed 14:00–17:00 (use for your hardest work)\n• **Avoid heavy lifting:** Sunday (high procrastination risk)\n• **Habit completion:** Finish pending habits before 20:00\n\nDeadline pressure is ${avgMakeIt > 70 ? 'manageable 💪' : 'HIGH — focus mode on! 🚨'}`;
    }
    if (lastMsg.includes('overwhelm') || lastMsg.includes('stress') || lastMsg.includes('anxiet')) {
      return `💙 **Calm-Down Protocol — you've got this:**\n\n1. **Take 3 slow deep breaths** right now\n2. **Pick exactly ONE task** — just the most critical one\n3. **Set a 25-minute Pomodoro timer** and start — don't overthink\n4. **Activate Panic Mode** for a structured rescue plan\n5. Remember: you have a ${bestStreak}-day streak on "${bestHabit?.title}" — you're capable!\n\nYou have ${tasks.length} tasks. That's manageable with focus. Let's go! 💪`;
    }
    if (lastMsg.includes('doing') || lastMsg.includes('progress') || lastMsg.includes('how am i')) {
      return `🏆 **Your Progress Report:**\n\n• **Tasks Active:** ${tasks.length} (${criticalTasks.length} need urgent attention)\n• **Overall Health:** ${avgMakeIt > 70 ? '🟢 Good' : avgMakeIt > 50 ? '🟡 Watch out' : '🔴 Action needed'} (${avgMakeIt}% avg completion probability)\n• **Habits Today:** ${HABITS.filter(h => h.completed).length}/${HABITS.length} done\n• **Best Streak:** ${bestStreak} days ("${bestHabit?.title}")\n• **Weakest Habit:** "${HABITS.find(h => h.streak === Math.min(...HABITS.map(h => h.streak)))?.title}" (${Math.min(...HABITS.map(h => h.streak))}d)\n\n${avgMakeIt > 70 ? "You're on track! Keep the momentum 🚀" : "Time to focus — use Panic Mode for your riskiest task! 🎯"}`;
    }
    return `I'm your LifeSaver AI! 🚀\n\nHere's your current snapshot:\n• **${tasks.length} active tasks** — ${criticalTasks.length} at high/critical risk\n• **Avg completion probability:** ${avgMakeIt}%\n• **Habits:** ${HABITS.filter(h => h.completed).length}/${HABITS.length} done today\n• **Best streak:** ${bestStreak} days on "${bestHabit?.title}"\n\nAsk me anything:\n• "What should I do first?"\n• "Analyze my risk"\n• "Suggest a new habit"\n• "Help me plan my schedule"\n• "I'm feeling overwhelmed"\n• "How am I doing overall?"`;
  };

  const sendChatMessage = async () => {
    if (!chatInput.trim() || chatLoading) return;
    const userMsg = { id: Date.now(), role: 'user', content: chatInput.trim(), timestamp: new Date() };
    const allMessages = [...chatMessages, userMsg];
    setChatMessages(allMessages);
    setChatInput('');
    setChatLoading(true);
    try {
      const historyForApi = allMessages.map(m => ({ role: m.role, content: m.content }));
      const response = await callGeminiDirectly(historyForApi);
      setChatMessages(prev => [...prev, { id: Date.now() + 1, role: 'assistant', content: response, timestamp: new Date() }]);
    } catch (err) {
      setChatMessages(prev => [...prev, {
        id: Date.now() + 1,
        role: 'assistant',
        content: `❌ Error: ${err.message}\n\nTo enable live AI responses, add your Gemini API key as VITE_GEMINI_API_KEY in frontend/.env.local`,
        timestamp: new Date()
      }]);
    } finally {
      setChatLoading(false);
    }
  };

  const handleRescue = (taskId) => {
    const task = tasks.find(t => t.id === taskId);
    if (task) {
      setPanicTaskId(taskId);
      setPanicActive(true);
      setPanicCountdown(2700);
      setPanicSubtasks([]);
      setPanicLogs([]);
      setPanicEmailDraft('');
      setPanicCalendarEvents([]);
      setPanicRescueStatus('PLANNING');
    }
  };

  // Real-time task synchronization via Firebase Realtime DB
  useEffect(() => {
    if (panicActive && panicTaskId) {
      fetch(`/api/voice/rescue/${panicTaskId}`, { method: 'POST' })
        .then(res => { if (!res.ok) console.error("Failed to trigger manual rescue on backend"); })
        .catch(err => console.error("Error triggering manual rescue:", err));

      const taskRef = ref(firebaseDb, `users/ninja_dev/tasks/${panicTaskId}`);
      const unsubscribe = onValue(taskRef, (snapshot) => {
        const data = snapshot.val();
        if (data) {
          if (data.subtasks) {
            const list = Object.keys(data.subtasks).map(key => ({
              id: key,
              title: data.subtasks[key].title,
              done: data.subtasks[key].done || data.subtasks[key].status === 'COMPLETED',
              minutes: data.subtasks[key].estimatedMinutes || 10,
              status: data.subtasks[key].status,
              orderIndex: data.subtasks[key].orderIndex
            }));
            list.sort((a, b) => (a.orderIndex || 0) - (b.orderIndex || 0));
            setPanicSubtasks(list);
          }
          if (data.logs) {
            const logList = Object.keys(data.logs).map(key => ({
              id: key,
              time: data.logs[key].time,
              text: data.logs[key].text
            })).sort((a, b) => a.time.localeCompare(b.time));
            setPanicLogs(logList);
          }
          setPanicEmailDraft(data.emailDraft || '');
          if (data.calendarEvents) setPanicCalendarEvents(data.calendarEvents);
          setPanicRescueStatus(data.status || 'PLANNING');
        }
      });
      return () => unsubscribe();
    }
  }, [panicActive, panicTaskId]);

  const handleToggleSubtask = async (st) => {
    const newDone = !st.done;
    const newStatus = newDone ? 'COMPLETED' : 'PENDING';
    // Optimistic update for fallback subtasks
    setPanicSubtasks(prev => prev.map(s => s.id === st.id ? { ...s, done: newDone, status: newStatus } : s));
    const subtaskRef = ref(firebaseDb, `users/ninja_dev/tasks/${panicTaskId}/subtasks/${st.id}`);
    try {
      await update(subtaskRef, { done: newDone, status: newStatus });
    } catch (err) {
      console.error("Failed to update Firebase subtask status", err);
    }
  };

  const formatTime = (seconds) => {
    const m = Math.floor(seconds / 60).toString().padStart(2, '0');
    const s = (seconds % 60).toString().padStart(2, '0');
    return `${m}:${s}`;
  };

  const avgRisk = tasks.reduce((sum, t) => sum + t.riskScore, 0) / Math.max(tasks.length, 1);
  const riskGaugeData = [
    { name: 'Risk', value: parseFloat((avgRisk * 10).toFixed(1)), fill: '#E84545' }
  ];

  return (
    <div className="app-container">
      {/* Sidebar Navigation */}
      <aside style={{
        width: '240px',
        backgroundColor: '#16213E',
        borderRight: '1px solid rgba(255, 255, 255, 0.08)',
        display: 'flex',
        flexDirection: 'column',
        padding: '1.5rem 1rem'
      }}>
        {/* Logo & Branding */}
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem', marginBottom: '2.5rem', paddingLeft: '0.5rem' }}>
          <div style={{
            backgroundColor: '#E84545',
            padding: '0.5rem',
            borderRadius: '8px',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center'
          }}>
            <ShieldAlert size={20} color="#fff" />
          </div>
          <div>
            <h2 style={{ fontSize: '1.25rem', fontWeight: '700', letterSpacing: '0.5px', color: '#fff', margin: 0 }}>LifeSaver</h2>
            <span style={{ fontSize: '0.75rem', color: '#9CA3AF', fontWeight: '500' }}>CODING NINJAS</span>
          </div>
        </div>

        {/* Navigation Options */}
        <nav style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem', flex: 1 }}>
          {[
            { name: 'Dashboard', icon: <LayoutDashboard size={20} /> },
            { name: 'Tasks', icon: <CheckSquare size={20} /> },
            { name: 'Calendar', icon: <Calendar size={20} /> },
            { name: 'Analytics', icon: <BarChart2 size={20} /> },
            { name: 'Voice Dump', icon: <Mic size={20} /> },
            { name: 'Habits', icon: <Flame size={20} /> },
            { name: 'AI Chat', icon: <MessageSquare size={20} /> },
            { name: 'Settings', icon: <Settings size={20} /> }
          ].map((item) => {
            const isSelected = activeTab === item.name;
            return (
              <button
                key={item.name}
                onClick={() => setActiveTab(item.name)}
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '1rem',
                  width: '100%',
                  padding: '0.85rem 1rem',
                  backgroundColor: isSelected ? '#0F3460' : 'transparent',
                  color: isSelected ? '#fff' : '#9CA3AF',
                  border: isSelected ? '1px solid rgba(232,69,69,0.3)' : '1px solid transparent',
                  borderRadius: '8px',
                  cursor: 'pointer',
                  fontFamily: 'var(--font-sans)',
                  fontSize: '0.95rem',
                  fontWeight: isSelected ? '600' : '500',
                  textAlign: 'left',
                  transition: 'var(--transition)'
                }}
              >
                {item.icon}
                {item.name}
                {item.name === 'AI Chat' && (
                  <span style={{ marginLeft: 'auto', width: '8px', height: '8px', backgroundColor: '#10B981', borderRadius: '50%' }} />
                )}
              </button>
            );
          })}
        </nav>

        {/* User Info */}
        <div style={{
          borderTop: '1px solid rgba(255, 255, 255, 0.08)',
          paddingTop: '1rem',
          display: 'flex',
          alignItems: 'center',
          gap: '0.75rem'
        }}>
          <div style={{
            width: '40px',
            height: '40px',
            borderRadius: '50%',
            background: 'linear-gradient(135deg, #E84545 0%, #0F3460 100%)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            color: '#fff',
            fontWeight: '700',
            fontSize: '0.9rem'
          }}>
            CN
          </div>
          <div>
            <p style={{ fontSize: '0.9rem', fontWeight: '600', color: '#fff', margin: 0 }}>Ninja Dev</p>
            <p style={{ fontSize: '0.75rem', color: '#9CA3AF', margin: 0 }}>ninja@lifesaver.com</p>
          </div>
        </div>
      </aside>

      {/* Main Layout Area */}
      <div className="main-layout">
        {/* Top Navbar */}
        <header style={{
          height: '70px',
          backgroundColor: '#16213E',
          borderBottom: '1px solid rgba(255, 255, 255, 0.08)',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          padding: '0 2rem'
        }}>
          <h1 style={{ fontSize: '1.5rem', fontWeight: '600', color: '#fff', margin: 0 }}>
            {activeTab === 'AI Chat' ? '🤖 AI Assistant' : `${activeTab} Overview`}
          </h1>

          <div style={{ display: 'flex', alignItems: 'center', gap: '1.5rem' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', color: '#9CA3AF', fontSize: '0.9rem' }}>
              <Clock size={16} />
              <span>{currentTime.toLocaleDateString()} {currentTime.toLocaleTimeString()}</span>
            </div>

            <div style={{ position: 'relative', cursor: 'pointer' }}>
              <Bell size={20} color="#9CA3AF" />
              {notifications.length > 0 && (
                <span style={{
                  position: 'absolute', top: '-4px', right: '-4px',
                  width: '8px', height: '8px', borderRadius: '50%', backgroundColor: '#E84545'
                }} />
              )}
            </div>

            <div style={{
              width: '32px', height: '32px', borderRadius: '50%',
              backgroundColor: '#E84545', display: 'flex', alignItems: 'center',
              justifyContent: 'center', fontWeight: '700', fontSize: '0.85rem', color: '#fff'
            }}>
              N
            </div>
          </div>
        </header>

        {/* Content Area */}
        <main className="content-area">
          <AnimatePresence mode="wait">
            <motion.div
              key={activeTab}
              initial={{ opacity: 0, y: 15 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -15 }}
              transition={{ duration: 0.2 }}
            >
              {/* HEADER ACTION ROW */}
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '2rem' }}>
                <div>
                  <h2 style={{ fontSize: '1.75rem', fontWeight: '700', color: '#fff', marginBottom: '0.25rem' }}>
                    Welcome back, Ninja!
                  </h2>
                  <p style={{ color: '#9CA3AF', fontSize: '0.95rem' }}>
                    Here is your real-time risk index and productivity pattern.
                  </p>
                </div>

                <div style={{ display: 'flex', gap: '1rem' }}>
                  <button
                    onClick={() => setShowNewTaskModal(true)}
                    className="btn-secondary"
                    style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}
                  >
                    <Plus size={18} /> Add Task
                  </button>
                  <button
                    onClick={() => setPanicActive(true)}
                    className="btn-primary pulse-panic"
                    style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', backgroundColor: '#E84545' }}
                  >
                    <AlertOctagon size={18} /> PANIC MODE
                  </button>
                </div>
              </div>

              {/* ── DASHBOARD TAB ── */}
              {activeTab === 'Dashboard' && (
                <div>
                  {/* Stats Row */}
                  <div style={{
                    display: 'grid',
                    gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
                    gap: '1.5rem',
                    marginBottom: '2rem'
                  }}>
                    {[
                      { title: 'Tasks Due Soon', value: tasks.filter(t => t.riskScore >= 7).length, desc: 'Needs immediate action', color: '#E84545' },
                      { title: 'At Critical Risk', value: tasks.filter(t => t.riskLevel === 'CRITICAL').length, desc: 'Will likely miss deadlines', color: '#E84545' },
                      { title: 'Completed Today', value: 8, desc: '+2 compared to yesterday', color: '#10B981' },
                      { title: 'Current Habit Streak', value: '12 Days', desc: 'Active Coding streak', icon: <Flame color="#FF6B6B" size={24} /> }
                    ].map((card, i) => (
                      <div key={i} className="glass-card" style={{ padding: '1.5rem' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                          <span style={{ fontSize: '0.85rem', color: '#9CA3AF', fontWeight: '500' }}>{card.title}</span>
                          {card.icon}
                        </div>
                        <h3 style={{ fontSize: '2rem', fontWeight: '700', color: '#fff', marginBottom: '0.25rem' }}>
                          {card.value}
                        </h3>
                        <p style={{ fontSize: '0.75rem', color: '#9CA3AF' }}>{card.desc}</p>
                      </div>
                    ))}
                  </div>

                  {/* Main Grid: Tasks & Widgets */}
                  <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '1.5rem' }}>
                    {/* Left Column: Task List */}
                    <div className="glass-card" style={{ padding: '1.5rem' }}>
                      <h3 style={{ fontSize: '1.25rem', fontWeight: '600', marginBottom: '1.5rem', color: '#fff' }}>
                        Risk-Sorted Active Tasks
                      </h3>

                      <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
                        {tasks.map((task) => {
                          const badgeColors = {
                            CRITICAL: '#E84545', HIGH: '#F97316', MEDIUM: '#F59E0B', LOW: '#10B981'
                          };
                          const countdown = taskCountdowns[task.id];
                          const isOverdue = countdown === 'OVERDUE';
                          const isShortTime = !isOverdue && countdown && !countdown.includes('d ');
                          return (
                            <div
                              key={task.id}
                              style={{
                                display: 'flex', flexDirection: 'column', padding: '1.25rem',
                                border: `1px solid ${isOverdue ? 'rgba(232,69,69,0.3)' : 'rgba(255,255,255,0.05)'}`,
                                borderRadius: '8px', backgroundColor: 'rgba(255,255,255,0.02)',
                                transition: 'var(--transition)'
                              }}
                            >
                              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'start', marginBottom: '0.75rem' }}>
                                <div>
                                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem', marginBottom: '0.25rem' }}>
                                    <span style={{
                                      fontSize: '0.75rem', fontWeight: '700', padding: '0.25rem 0.5rem',
                                      borderRadius: '4px', color: '#fff', backgroundColor: badgeColors[task.riskLevel]
                                    }}>
                                      {task.riskLevel}
                                    </span>
                                    <h4 style={{ fontSize: '1.05rem', fontWeight: '600', color: '#fff', margin: 0 }}>{task.title}</h4>
                                  </div>
                                  <p style={{ fontSize: '0.85rem', color: '#9CA3AF' }}>{task.description}</p>
                                </div>

                                {/* Live countdown */}
                                <div style={{
                                  display: 'flex', alignItems: 'center', gap: '0.4rem',
                                  fontSize: '0.82rem', fontWeight: '700', fontFamily: 'monospace',
                                  color: isOverdue ? '#E84545' : isShortTime ? '#F97316' : '#F59E0B',
                                  flexShrink: 0, marginLeft: '0.75rem',
                                  padding: '0.25rem 0.6rem',
                                  backgroundColor: isOverdue ? 'rgba(232,69,69,0.1)' : 'rgba(255,255,255,0.04)',
                                  borderRadius: '6px',
                                  border: `1px solid ${isOverdue ? 'rgba(232,69,69,0.3)' : 'rgba(255,255,255,0.08)'}`
                                }}>
                                  <Timer size={13} />
                                  <span>{isOverdue ? 'OVERDUE' : countdown || '...'}</span>
                                </div>
                              </div>

                              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '1rem' }}>
                                {task.tags.map((tag, tIdx) => (
                                  <span key={tIdx} style={{ fontSize: '0.75rem', color: '#9CA3AF', backgroundColor: '#0F3460', padding: '0.15rem 0.5rem', borderRadius: '4px' }}>
                                    #{tag}
                                  </span>
                                ))}
                              </div>

                              <div style={{ display: 'flex', alignItems: 'center', gap: '1rem', borderTop: '1px solid rgba(255,255,255,0.05)', paddingTop: '1rem' }}>
                                <div style={{ flex: 1 }}>
                                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.75rem', color: '#9CA3AF', marginBottom: '0.25rem' }}>
                                    <span>Will I Make It?</span>
                                    <span style={{ fontWeight: '600', color: task.willMakeIt > 50 ? '#10B981' : '#E84545' }}>{task.willMakeIt}%</span>
                                  </div>
                                  <div style={{ width: '100%', height: '6px', backgroundColor: 'rgba(255,255,255,0.1)', borderRadius: '3px', overflow: 'hidden' }}>
                                    <div style={{ width: `${task.willMakeIt}%`, height: '100%', backgroundColor: task.willMakeIt > 50 ? '#10B981' : '#E84545', borderRadius: '3px', transition: 'width 0.5s ease' }} />
                                  </div>
                                </div>

                                <div style={{ display: 'flex', gap: '0.5rem' }}>
                                  <button
                                    onClick={() => handleRescue(task.id)}
                                    style={{
                                      backgroundColor: '#E84545', color: '#fff', border: 'none',
                                      padding: '0.4rem 0.75rem', borderRadius: '4px', fontSize: '0.8rem',
                                      fontWeight: '600', cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '0.25rem'
                                    }}
                                  >
                                    <Sparkles size={12} /> Rescue
                                  </button>
                                  <button
                                    onClick={() => {
                                      setTasks(tasks.filter(t => t.id !== task.id));
                                      setNotifications([{ id: Date.now(), text: `Task "${task.title}" completed!`, type: 'info' }, ...notifications]);
                                    }}
                                    style={{
                                      backgroundColor: 'transparent', color: '#10B981',
                                      border: '1px solid #10B981', padding: '0.4rem 0.75rem',
                                      borderRadius: '4px', fontSize: '0.8rem', fontWeight: '600', cursor: 'pointer'
                                    }}
                                  >
                                    Complete
                                  </button>
                                </div>
                              </div>
                            </div>
                          );
                        })}
                      </div>
                    </div>

                    {/* Right Column: Gauges and Widgets */}
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                      {/* Risk Gauge */}
                      <div className="glass-card" style={{ padding: '1.5rem', display: 'flex', flexDirection: 'column', alignItems: 'center' }}>
                        <h3 style={{ fontSize: '1.1rem', fontWeight: '600', color: '#fff', marginBottom: '1rem', alignSelf: 'start' }}>
                          Overall Risk Index
                        </h3>
                        <div style={{ width: '100%', height: '160px', position: 'relative' }}>
                          <ResponsiveContainer width="100%" height="100%">
                            <RadialBarChart cx="50%" cy="50%" innerRadius="70%" outerRadius="100%" barSize={10} data={riskGaugeData} startAngle={180} endAngle={0}>
                              <RadialBar minAngle={15} background clockWise dataKey="value" />
                            </RadialBarChart>
                          </ResponsiveContainer>
                          <div style={{ position: 'absolute', top: '55%', left: '50%', transform: 'translate(-50%, -50%)', textAlign: 'center' }}>
                            <span style={{ fontSize: '2rem', fontWeight: '700', color: '#fff' }}>{parseFloat(avgRisk.toFixed(1))}</span>
                            <p style={{ fontSize: '0.75rem', color: '#E84545', fontWeight: '600' }}>CRITICAL INDEX</p>
                          </div>
                        </div>
                      </div>

                      {/* Peak Productivity Hours */}
                      <div className="glass-card" style={{ padding: '1.5rem' }}>
                        <h3 style={{ fontSize: '1.1rem', fontWeight: '600', color: '#fff', marginBottom: '1rem' }}>
                          Peak Productivity Hours
                        </h3>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                          {[
                            { label: 'Most Productive:', value: 'Wed Afternoon (14:00 - 17:00)', color: '#10B981' },
                            { label: 'Worst Day:', value: 'Sunday (Peak Procrastination)', color: '#E84545' },
                            { label: 'Calendar Load today:', value: '3 Syncs scheduled', color: '#fff' }
                          ].map((row, i) => (
                            <div key={i} style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.85rem' }}>
                              <span style={{ color: '#9CA3AF' }}>{row.label}</span>
                              <span style={{ color: row.color, fontWeight: '600' }}>{row.value}</span>
                            </div>
                          ))}
                        </div>
                      </div>

                      {/* Time Remaining per Task */}
                      <div className="glass-card" style={{ padding: '1.5rem' }}>
                        <h3 style={{ fontSize: '1.05rem', fontWeight: '600', color: '#fff', marginBottom: '1rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                          <Timer size={17} color="#E84545" /> Deadline Timers
                        </h3>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '0.6rem' }}>
                          {tasks.map(task => {
                            const countdown = taskCountdowns[task.id];
                            const isOverdue = countdown === 'OVERDUE';
                            const isShort = !isOverdue && countdown && !countdown.includes('d ');
                            return (
                              <div key={task.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '0.55rem 0.75rem', backgroundColor: 'rgba(255,255,255,0.02)', borderRadius: '6px', border: `1px solid ${isOverdue ? 'rgba(232,69,69,0.3)' : 'rgba(255,255,255,0.05)'}` }}>
                                <span style={{ color: '#fff', fontSize: '0.78rem', fontWeight: '500', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', flex: 1, marginRight: '0.5rem' }}>{task.title}</span>
                                <span style={{ fontSize: '0.78rem', fontWeight: '800', fontFamily: 'monospace', color: isOverdue ? '#E84545' : isShort ? '#F97316' : '#10B981', flexShrink: 0 }}>
                                  {isOverdue ? '⚠ OVERDUE' : countdown || '...'}
                                </span>
                              </div>
                            );
                          })}
                        </div>
                      </div>
                    </div>
                  </div>

                  {/* Deadline Countdown Strip */}
                  <div style={{ marginTop: '1.5rem' }}>
                    <h3 style={{ fontSize: '1.05rem', fontWeight: '600', color: '#fff', marginBottom: '1rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                      <Zap size={17} color="#F59E0B" /> All Task Deadlines at a Glance
                    </h3>
                    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: '1rem' }}>
                      {tasks.map(task => {
                        const countdown = taskCountdowns[task.id];
                        const isOverdue = countdown === 'OVERDUE';
                        const isShort = !isOverdue && countdown && !countdown.includes('d ');
                        const badgeColors = { CRITICAL: '#E84545', HIGH: '#F97316', MEDIUM: '#F59E0B', LOW: '#10B981' };
                        return (
                          <div key={task.id} style={{
                            padding: '1rem 1.25rem', backgroundColor: '#16213E',
                            border: `1px solid ${isOverdue ? 'rgba(232,69,69,0.4)' : 'rgba(255,255,255,0.06)'}`,
                            borderRadius: '10px', display: 'flex', justifyContent: 'space-between',
                            alignItems: 'center', gap: '0.75rem', transition: 'var(--transition)'
                          }}>
                            <div style={{ flex: 1, minWidth: 0 }}>
                              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.2rem' }}>
                                <span style={{ width: '8px', height: '8px', borderRadius: '50%', backgroundColor: badgeColors[task.riskLevel], flexShrink: 0 }} />
                                <span style={{ color: '#fff', fontSize: '0.85rem', fontWeight: '600', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{task.title}</span>
                              </div>
                              <span style={{ fontSize: '0.72rem', color: '#9CA3AF' }}>{task.category} · Due {new Date(task.deadline).toLocaleDateString()}</span>
                            </div>
                            <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'flex-end', flexShrink: 0 }}>
                              <span style={{ fontSize: '0.9rem', fontWeight: '800', fontFamily: 'monospace', color: isOverdue ? '#E84545' : isShort ? '#F97316' : '#10B981' }}>
                                {isOverdue ? '⚠ OVERDUE' : countdown || '...'}
                              </span>
                              <span style={{ fontSize: '0.67rem', color: '#6B7280', marginTop: '0.1rem' }}>time remaining</span>
                            </div>
                          </div>
                        );
                      })}
                    </div>
                  </div>
                </div>
              )}

              {/* ── TASKS TAB ── */}
              {activeTab === 'Tasks' && (
                <div className="glass-card" style={{ padding: '2rem' }}>
                  <h3 style={{ fontSize: '1.5rem', color: '#fff', marginBottom: '1.5rem' }}>Task Management Workspace</h3>
                  <p style={{ color: '#9CA3AF', marginBottom: '1.5rem' }}>Create, update, and schedule tasks directly linked to Google Calendar.</p>

                  <form onSubmit={handleCreateTask} style={{ display: 'flex', gap: '1rem', marginBottom: '2rem' }}>
                    <input
                      type="text" placeholder="Task title..." value={newTaskTitle}
                      onChange={(e) => setNewTaskTitle(e.target.value)}
                      style={{ flex: 1, padding: '0.85rem 1rem', backgroundColor: '#16213E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '8px', color: '#fff', fontSize: '0.95rem' }}
                    />
                    <input
                      type="datetime-local" value={newTaskDeadline}
                      onChange={(e) => setNewTaskDeadline(e.target.value)}
                      style={{ padding: '0.85rem 1rem', backgroundColor: '#16213E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '8px', color: '#fff', fontSize: '0.95rem' }}
                    />
                    <button type="submit" className="btn-primary">Add Task</button>
                  </form>

                  <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
                    {tasks.map(t => {
                      const countdown = taskCountdowns[t.id];
                      const isOverdue = countdown === 'OVERDUE';
                      return (
                        <div key={t.id} style={{ padding: '1rem 1.25rem', border: '1px solid rgba(255,255,255,0.05)', borderRadius: '8px', display: 'flex', justifyContent: 'space-between', alignItems: 'center', backgroundColor: 'rgba(255,255,255,0.01)' }}>
                          <div>
                            <h4 style={{ color: '#fff', fontSize: '1rem', margin: 0, marginBottom: '0.25rem' }}>{t.title}</h4>
                            <span style={{ fontSize: '0.8rem', color: '#9CA3AF' }}>
                              Due {new Date(t.deadline).toLocaleString()} · {t.category}
                            </span>
                          </div>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '1rem' }}>
                            <span style={{ fontFamily: 'monospace', fontWeight: '700', fontSize: '0.85rem', color: isOverdue ? '#E84545' : '#F59E0B' }}>
                              {countdown || '...'}
                            </span>
                            <span style={{ color: '#E84545', fontWeight: '600', fontSize: '0.85rem' }}>Risk: {t.riskScore}/10</span>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </div>
              )}

              {/* ── CALENDAR TAB ── */}
              {activeTab === 'Calendar' && (
                <div className="glass-card" style={{ padding: '2rem' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.5rem' }}>
                    <div>
                      <h3 style={{ fontSize: '1.5rem', color: '#fff', marginBottom: '0.25rem' }}>Schedule Planner</h3>
                      <p style={{ color: '#9CA3AF' }}>Real-time synchronization with Google Calendar. Tangerine highlight indicates auto-blocked focus slots.</p>
                    </div>
                    <span style={{ fontSize: '0.9rem', color: '#10B981', display: 'flex', alignItems: 'center', gap: '0.25rem' }}>
                      <span style={{ width: '8px', height: '8px', borderRadius: '50%', backgroundColor: '#10B981' }} /> Connected to Google API
                    </span>
                  </div>

                  <div style={{ display: 'grid', gridTemplateColumns: 'repeat(7, 1fr)', gap: '1rem' }}>
                    {['Mon 29', 'Tue 30', 'Wed 1 (Today)', 'Thu 2', 'Fri 3', 'Sat 4', 'Sun 5'].map((day, idx) => {
                      const isToday = idx === 2;
                      return (
                        <div key={idx} style={{
                          backgroundColor: isToday ? 'rgba(232,69,69,0.05)' : 'rgba(255,255,255,0.02)',
                          border: isToday ? '1px solid #E84545' : '1px solid rgba(255,255,255,0.05)',
                          borderRadius: '8px', minHeight: '280px', padding: '0.75rem'
                        }}>
                          <span style={{ fontSize: '0.85rem', fontWeight: '600', color: isToday ? '#E84545' : '#fff' }}>{day}</span>
                          {idx === 2 && (
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem', marginTop: '1rem' }}>
                              <div style={{ backgroundColor: '#0F3460', borderLeft: '4px solid #3B82F6', padding: '0.4rem', borderRadius: '4px', fontSize: '0.75rem' }}>
                                <p style={{ fontWeight: '600', margin: 0 }}>Team Sync</p>
                                <span style={{ color: '#9CA3AF' }}>14:00 - 15:00</span>
                              </div>
                              <div style={{ backgroundColor: 'rgba(232,69,69,0.15)', borderLeft: '4px solid #E84545', padding: '0.4rem', borderRadius: '4px', fontSize: '0.75rem' }}>
                                <p style={{ fontWeight: '700', color: '#FF6B6B', margin: 0 }}>🎯 Focus: CS Project</p>
                                <span style={{ color: '#FF6B6B' }}>18:00 - 19:00</span>
                              </div>
                            </div>
                          )}
                          {idx === 3 && (
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem', marginTop: '1rem' }}>
                              <div style={{ backgroundColor: '#0F3460', borderLeft: '4px solid #3B82F6', padding: '0.4rem', borderRadius: '4px', fontSize: '0.75rem' }}>
                                <p style={{ fontWeight: '600', margin: 0 }}>Analytics review</p>
                                <span style={{ color: '#9CA3AF' }}>16:00 - 16:30</span>
                              </div>
                            </div>
                          )}
                          {idx === 4 && (
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem', marginTop: '1rem' }}>
                              <div style={{ backgroundColor: 'rgba(16,185,129,0.1)', borderLeft: '4px solid #10B981', padding: '0.4rem', borderRadius: '4px', fontSize: '0.75rem' }}>
                                <p style={{ fontWeight: '600', color: '#10B981', margin: 0 }}>🏋️ Gym Session</p>
                                <span style={{ color: '#9CA3AF' }}>07:00 - 08:00</span>
                              </div>
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                </div>
              )}

              {/* ── ANALYTICS TAB ── */}
              {activeTab === 'Analytics' && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                  <div className="glass-card" style={{ padding: '2rem' }}>
                    <h3 style={{ fontSize: '1.5rem', color: '#fff', marginBottom: '1rem' }}>Procrastination Heatmap & Analytics</h3>
                    <p style={{ color: '#9CA3AF', marginBottom: '2rem' }}>Detailed breakdown of when you are most productive and when you tend to delay tasks.</p>
                    <div style={{ width: '100%', height: '300px' }}>
                      <ResponsiveContainer width="100%" height="100%">
                        <LineChart data={ANALYTICS_DATA}>
                          <CartesianGrid strokeDasharray="3 3" stroke="rgba(255,255,255,0.05)" />
                          <XAxis dataKey="day" stroke="#9CA3AF" />
                          <YAxis stroke="#9CA3AF" />
                          <Tooltip contentStyle={{ backgroundColor: '#16213E', borderColor: 'rgba(255,255,255,0.1)' }} />
                          <Line type="monotone" dataKey="completion" stroke="#10B981" strokeWidth={3} name="Completion Rate (%)" />
                          <Line type="monotone" dataKey="procrastination" stroke="#E84545" strokeWidth={3} name="Procrastination Score" />
                        </LineChart>
                      </ResponsiveContainer>
                    </div>
                  </div>

                  {/* Insights row */}
                  <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '1.5rem' }}>
                    {[
                      { label: 'Best Day', value: 'Saturday', sub: '95% completion rate', color: '#10B981' },
                      { label: 'Worst Day', value: 'Wednesday', sub: '80 procrastination score', color: '#E84545' },
                      { label: 'Avg Completion', value: `${Math.round(ANALYTICS_DATA.reduce((s, d) => s + d.completion, 0) / ANALYTICS_DATA.length)}%`, sub: 'across this week', color: '#F59E0B' }
                    ].map((item, i) => (
                      <div key={i} className="glass-card" style={{ padding: '1.5rem' }}>
                        <p style={{ color: '#9CA3AF', fontSize: '0.85rem', margin: 0 }}>{item.label}</p>
                        <h3 style={{ color: item.color, fontSize: '1.75rem', fontWeight: '700', margin: '0.25rem 0' }}>{item.value}</h3>
                        <p style={{ color: '#6B7280', fontSize: '0.8rem', margin: 0 }}>{item.sub}</p>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {/* ── HABITS TAB ── */}
              {activeTab === 'Habits' && (
                <div className="glass-card" style={{ padding: '2rem' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '2rem' }}>
                    <div>
                      <h3 style={{ fontSize: '1.5rem', color: '#fff', marginBottom: '0.5rem' }}>Habit & Focus Tracker</h3>
                      <p style={{ color: '#9CA3AF', margin: 0 }}>Maintain consistent habits and gain multiplier badges.</p>
                    </div>
                    <button
                      onClick={() => {
                        setChatInput('Based on my current habit streaks and productivity patterns, suggest a new habit I should develop and explain why it fits my profile.');
                        setChatOpen(true);
                        setActiveTab('AI Chat');
                      }}
                      className="btn-secondary"
                      style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontSize: '0.85rem', padding: '0.6rem 1.1rem', whiteSpace: 'nowrap', flexShrink: 0 }}
                    >
                      <Sparkles size={16} color="#E84545" /> AI Habit Suggestion
                    </button>
                  </div>

                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '2rem' }}>
                    <div>
                      <h4 style={{ fontSize: '1.15rem', color: '#fff', marginBottom: '1rem' }}>Daily Habits</h4>
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
                        {HABITS.map(h => (
                          <div key={h.id} style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', padding: '1rem', border: '1px solid rgba(255,255,255,0.05)', borderRadius: '8px', backgroundColor: h.completed ? 'rgba(16,185,129,0.04)' : 'transparent' }}>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '1rem' }}>
                              <div style={{
                                width: '24px', height: '24px', borderRadius: '4px',
                                border: `2px solid ${h.completed ? '#10B981' : '#E84545'}`,
                                display: 'flex', alignItems: 'center', justifyContent: 'center',
                                backgroundColor: h.completed ? '#10B981' : 'transparent', cursor: 'pointer'
                              }}>
                                {h.completed && <Check size={16} color="#fff" />}
                              </div>
                              <span style={{ color: '#fff', textDecoration: h.completed ? 'line-through' : 'none', opacity: h.completed ? 0.7 : 1 }}>{h.title}</span>
                            </div>
                            <span style={{ fontSize: '0.85rem', color: '#FF6B6B', display: 'flex', alignItems: 'center', gap: '0.25rem' }}>
                              <Flame size={14} /> {h.streak}d streak
                            </span>
                          </div>
                        ))}
                      </div>
                    </div>

                    <div>
                      <h4 style={{ fontSize: '1.15rem', color: '#fff', marginBottom: '1rem' }}>Badges & Streak Achievements</h4>
                      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem' }}>
                        {[
                          { title: 'Task Ninja', desc: 'Complete 10 tasks in 1 day', unlocked: true },
                          { title: 'OAuth Guru', desc: 'Secure Google Calendar', unlocked: true },
                          { title: 'Time Lord', desc: 'Block 20 focus slots', unlocked: false },
                          { title: 'Unstoppable', desc: '14-day Habit streak', unlocked: false }
                        ].map((badge, idx) => (
                          <div key={idx} style={{
                            padding: '1rem', border: '1px solid rgba(255,255,255,0.05)',
                            borderRadius: '8px', backgroundColor: badge.unlocked ? 'rgba(16,185,129,0.05)' : 'rgba(255,255,255,0.01)',
                            opacity: badge.unlocked ? 1 : 0.4, textAlign: 'center'
                          }}>
                            <Award size={36} color={badge.unlocked ? '#10B981' : '#9CA3AF'} style={{ marginBottom: '0.5rem' }} />
                            <h5 style={{ color: '#fff', fontSize: '0.95rem', fontWeight: '600', margin: '0 0 0.25rem' }}>{badge.title}</h5>
                            <p style={{ color: '#9CA3AF', fontSize: '0.75rem', margin: 0 }}>{badge.desc}</p>
                          </div>
                        ))}
                      </div>
                    </div>
                  </div>
                </div>
              )}

              {/* ── VOICE DUMP TAB ── */}
              {activeTab === 'Voice Dump' && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                  <div className="glass-card" style={{
                    padding: '2rem',
                    background: 'linear-gradient(135deg, rgba(232,69,69,0.12) 0%, rgba(15,52,96,0.3) 100%)',
                    borderColor: 'rgba(232,69,69,0.3)'
                  }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '1rem', marginBottom: '0.5rem' }}>
                      <div style={{ backgroundColor: '#E84545', borderRadius: '10px', padding: '0.75rem', display: 'flex' }}>
                        <Mic size={24} color="#fff" />
                      </div>
                      <div>
                        <h3 style={{ color: '#fff', fontSize: '1.5rem', fontWeight: '700', margin: 0 }}>Voice Task Dump</h3>
                        <p style={{ color: '#9CA3AF', margin: '0.25rem 0 0' }}>
                          Speak your tasks naturally — Gemini AI extracts, structures, and schedules them automatically.
                        </p>
                      </div>
                    </div>
                  </div>

                  <div className="glass-card" style={{ padding: '2rem' }}>
                    <h4 style={{ color: '#fff', fontSize: '1.15rem', fontWeight: '600', marginBottom: '1.5rem' }}>
                      Step 1 — Record Your Voice Note
                    </h4>

                    <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '1.5rem' }}>
                      <button
                        id="voice-mic-btn"
                        onClick={voiceRecording ? stopRecording : startRecording}
                        style={{
                          width: '90px', height: '90px', borderRadius: '50%', border: 'none', cursor: 'pointer',
                          backgroundColor: voiceRecording ? '#E84545' : '#0F3460', display: 'flex',
                          alignItems: 'center', justifyContent: 'center',
                          boxShadow: voiceRecording ? '0 0 0 12px rgba(232,69,69,0.15), 0 0 0 24px rgba(232,69,69,0.08)' : 'none',
                          transition: 'all 0.3s ease'
                        }}
                        className={voiceRecording ? 'pulse-panic' : ''}
                      >
                        {voiceRecording ? <MicOff size={36} color="#fff" /> : <Mic size={36} color="#fff" />}
                      </button>

                      {voiceRecording && (
                        <div className="voice-waveform">
                          {Array.from({ length: 20 }).map((_, i) => (
                            <span key={i} className="voice-bar" style={{ animationDelay: `${i * 0.07}s` }} />
                          ))}
                        </div>
                      )}

                      <p style={{ color: voiceRecording ? '#E84545' : '#9CA3AF', fontSize: '0.9rem', fontWeight: '600' }}>
                        {voiceRecording ? '● Recording... Click to stop' : 'Click microphone to start recording'}
                      </p>
                    </div>

                    {voiceTranscript && (
                      <div style={{ marginTop: '1.5rem', padding: '1rem', backgroundColor: 'rgba(15,52,96,0.5)', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '8px' }}>
                        <p style={{ color: '#9CA3AF', fontSize: '0.75rem', marginBottom: '0.5rem', fontWeight: '600', textTransform: 'uppercase', letterSpacing: '0.5px' }}>Transcript</p>
                        <p style={{ color: '#fff', lineHeight: '1.6', margin: 0 }}>{voiceTranscript}</p>
                      </div>
                    )}

                    {voiceError && (
                      <div style={{ marginTop: '1rem', padding: '0.75rem 1rem', backgroundColor: 'rgba(232,69,69,0.1)', border: '1px solid rgba(232,69,69,0.3)', borderRadius: '8px', color: '#FF6B6B', fontSize: '0.9rem' }}>
                        {voiceError}
                      </div>
                    )}

                    <div style={{ display: 'flex', gap: '1rem', marginTop: '1.5rem' }}>
                      <button
                        id="voice-parse-btn"
                        onClick={parseVoiceTranscript}
                        disabled={!voiceTranscript.trim() || voiceParsing || voiceRecording}
                        className="btn-primary"
                        style={{ flex: 1, display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '0.5rem', opacity: (!voiceTranscript.trim() || voiceParsing || voiceRecording) ? 0.5 : 1 }}
                      >
                        {voiceParsing
                          ? <><Loader2 size={16} className="spin" /> Parsing your tasks...</>
                          : <><Sparkles size={16} /> Parse with Gemini AI</>}
                      </button>

                      <label id="voice-upload-label" style={{ padding: '0.75rem 1.25rem', backgroundColor: '#0F3460', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '8px', color: '#fff', cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '0.5rem', fontSize: '0.9rem', fontWeight: '600' }}>
                        <Upload size={16} /> Upload Audio
                        <input type="file" accept="audio/*" style={{ display: 'none' }}
                          onChange={async (e) => {
                            const file = e.target.files[0];
                            if (!file) return;
                            const fd = new FormData();
                            fd.append('file', file);
                            setVoiceParsing(true);
                            setVoiceError(null);
                            try {
                              const res = await fetch('/api/voice/upload', { method: 'POST', body: fd });
                              if (!res.ok) throw new Error('Upload failed');
                              const data = await res.json();
                              setVoiceParsed(data);
                              setVoiceChecked(data.map((_, i) => i));
                            } catch (err) {
                              setVoiceError('Audio upload failed. Make sure GCS Speech-to-Text is configured.');
                            } finally {
                              setVoiceParsing(false);
                            }
                          }}
                        />
                      </label>
                    </div>
                  </div>

                  {voiceParsed && !voiceSaved && (
                    <motion.div initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} className="glass-card" style={{ padding: '2rem' }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.25rem' }}>
                        <h4 style={{ color: '#fff', fontSize: '1.15rem', fontWeight: '600', margin: 0 }}>Step 2 — Review & Confirm Tasks</h4>
                        <span style={{ fontSize: '0.8rem', color: '#9CA3AF' }}>{voiceChecked.length} of {voiceParsed.length} selected</span>
                      </div>

                      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem', marginBottom: '1.5rem' }}>
                        {voiceParsed.map((task, idx) => {
                          const isChecked = voiceChecked.includes(idx);
                          const priColor = task.priority === 'HIGH' ? '#E84545' : task.priority === 'MEDIUM' ? '#F59E0B' : '#10B981';
                          return (
                            <div
                              key={idx}
                              onClick={() => toggleVoiceTask(idx)}
                              style={{
                                display: 'flex', alignItems: 'center', gap: '1rem', padding: '1rem 1.25rem',
                                backgroundColor: isChecked ? 'rgba(15,52,96,0.6)' : 'rgba(255,255,255,0.02)',
                                border: isChecked ? '1px solid rgba(59,130,246,0.4)' : '1px solid rgba(255,255,255,0.05)',
                                borderRadius: '8px', cursor: 'pointer', transition: 'all 0.2s ease'
                              }}
                            >
                              <div style={{ width: '20px', height: '20px', borderRadius: '4px', flexShrink: 0, border: `2px solid ${isChecked ? '#3B82F6' : '#9CA3AF'}`, backgroundColor: isChecked ? '#3B82F6' : 'transparent', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                                {isChecked && <Check size={13} color="#fff" />}
                              </div>
                              <div style={{ flex: 1, minWidth: 0 }}>
                                <p style={{ color: '#fff', fontWeight: '600', margin: 0, marginBottom: '0.25rem', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>{task.title}</p>
                                <div style={{ display: 'flex', gap: '0.75rem', flexWrap: 'wrap' }}>
                                  <span style={{ fontSize: '0.75rem', color: '#9CA3AF' }}>📅 {task.deadline ? new Date(task.deadline).toLocaleString() : 'No deadline'}</span>
                                  <span style={{ fontSize: '0.75rem', color: '#9CA3AF' }}>⏱ {task.estimatedMinutes ?? '?'} min</span>
                                  <span style={{ fontSize: '0.75rem', color: '#9CA3AF' }}>🏷 {task.category}</span>
                                </div>
                              </div>
                              <span style={{ fontSize: '0.75rem', fontWeight: '700', padding: '0.2rem 0.6rem', borderRadius: '4px', backgroundColor: `${priColor}22`, color: priColor, flexShrink: 0 }}>
                                {task.priority}
                              </span>
                            </div>
                          );
                        })}
                      </div>

                      <button
                        id="voice-save-btn"
                        onClick={saveVoiceTasks}
                        disabled={voiceChecked.length === 0}
                        className="btn-primary"
                        style={{ width: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '0.5rem', opacity: voiceChecked.length === 0 ? 0.4 : 1 }}
                      >
                        <SquareCheck size={18} />
                        Save {voiceChecked.length} Task{voiceChecked.length !== 1 ? 's' : ''} to Dashboard
                      </button>
                    </motion.div>
                  )}

                  {voiceSaved && (
                    <motion.div initial={{ opacity: 0, scale: 0.97 }} animate={{ opacity: 1, scale: 1 }} className="glass-card" style={{ padding: '2.5rem', textAlign: 'center' }}>
                      <CheckCircle size={56} color="#10B981" style={{ marginBottom: '1rem' }} />
                      <h3 style={{ color: '#fff', fontSize: '1.5rem', fontWeight: '700' }}>Tasks Saved!</h3>
                      <p style={{ color: '#9CA3AF', marginBottom: '1.5rem' }}>Your voice tasks have been added to the dashboard and risk-scored.</p>
                      <button onClick={() => { setVoiceSaved(false); setVoiceParsed(null); setVoiceTranscript(''); }} className="btn-secondary">
                        Record Another Note
                      </button>
                    </motion.div>
                  )}
                </div>
              )}

              {/* ── AI CHAT TAB ── */}
              {activeTab === 'AI Chat' && (
                <div style={{ display: 'flex', flexDirection: 'column', height: 'calc(100vh - 220px)' }}>
                  {/* Header banner */}
                  <div className="glass-card" style={{
                    padding: '1.5rem', marginBottom: '1.5rem', flexShrink: 0,
                    background: 'linear-gradient(135deg, rgba(232,69,69,0.15) 0%, rgba(15,52,96,0.4) 100%)',
                    borderColor: 'rgba(232,69,69,0.3)'
                  }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '1rem' }}>
                      <div style={{ width: '52px', height: '52px', borderRadius: '14px', background: 'linear-gradient(135deg, #E84545 0%, #0F3460 100%)', display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                        <Bot size={26} color="#fff" />
                      </div>
                      <div style={{ flex: 1 }}>
                        <h3 style={{ color: '#fff', fontSize: '1.4rem', fontWeight: '700', margin: 0 }}>LifeSaver AI Assistant</h3>
                        <p style={{ color: '#9CA3AF', margin: '0.25rem 0 0', fontSize: '0.9rem' }}>Powered by Gemini · Fully aware of your tasks, habits & schedule</p>
                      </div>
                      <div style={{ display: 'flex', gap: '2rem', flexShrink: 0 }}>
                        {[
                          { label: 'Active Tasks', value: tasks.length, color: '#E84545' },
                          { label: 'High Risk', value: tasks.filter(t => t.riskLevel === 'CRITICAL' || t.riskLevel === 'HIGH').length, color: '#F97316' },
                          { label: 'Habits Done', value: `${HABITS.filter(h => h.completed).length}/${HABITS.length}`, color: '#10B981' }
                        ].map(stat => (
                          <div key={stat.label} style={{ textAlign: 'center' }}>
                            <div style={{ fontSize: '1.75rem', fontWeight: '800', color: stat.color, lineHeight: 1 }}>{stat.value}</div>
                            <div style={{ fontSize: '0.72rem', color: '#9CA3AF', marginTop: '0.25rem' }}>{stat.label}</div>
                          </div>
                        ))}
                      </div>
                    </div>
                  </div>

                  {/* Quick prompt buttons */}
                  <div style={{ display: 'flex', gap: '0.75rem', marginBottom: '1.25rem', flexWrap: 'wrap', flexShrink: 0 }}>
                    {[
                      { label: '🎯 What to do first?', prompt: 'What should I do first based on my current tasks and deadlines?' },
                      { label: '🔥 Suggest a new habit', prompt: 'Based on my habit streaks and productivity patterns, suggest a new habit I should develop.' },
                      { label: '📊 Analyze my risk', prompt: 'Give me a detailed risk analysis of all my current tasks.' },
                      { label: '📅 Plan my schedule', prompt: 'Help me plan my schedule for today based on my tasks and deadlines.' },
                      { label: '😰 I\'m overwhelmed', prompt: 'I feel overwhelmed by my tasks. Help me calm down and prioritize.' },
                      { label: '🏆 How am I doing?', prompt: 'Give me an overall assessment of my tasks, habits, and productivity.' }
                    ].map(q => (
                      <button
                        key={q.label}
                        onClick={() => setChatInput(q.prompt)}
                        className="btn-secondary"
                        style={{ fontSize: '0.83rem', padding: '0.45rem 1rem', borderRadius: '20px', whiteSpace: 'nowrap' }}
                      >
                        {q.label}
                      </button>
                    ))}
                  </div>

                  {/* Chat panel */}
                  <div className="glass-card" style={{ flex: 1, display: 'flex', flexDirection: 'column', overflow: 'hidden', minHeight: 0 }}>
                    {/* Messages */}
                    <div style={{ flex: 1, overflowY: 'auto', padding: '1.5rem', display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
                      {chatMessages.map(msg => (
                        <div key={msg.id} style={{ display: 'flex', flexDirection: 'column', alignItems: msg.role === 'user' ? 'flex-end' : 'flex-start' }}>
                          <div style={{ display: 'flex', alignItems: 'flex-end', gap: '0.6rem', flexDirection: msg.role === 'user' ? 'row-reverse' : 'row' }}>
                            <div style={{ width: '30px', height: '30px', borderRadius: '50%', flexShrink: 0, backgroundColor: msg.role === 'user' ? '#E84545' : '#0F3460', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                              {msg.role === 'user'
                                ? <span style={{ color: '#fff', fontSize: '0.78rem', fontWeight: '700' }}>N</span>
                                : <Bot size={15} color="#fff" />
                              }
                            </div>
                            <div style={{
                              maxWidth: '72%', padding: '0.9rem 1.25rem',
                              borderRadius: msg.role === 'user' ? '16px 16px 4px 16px' : '4px 16px 16px 16px',
                              backgroundColor: msg.role === 'user' ? '#E84545' : 'rgba(15,52,96,0.7)',
                              border: msg.role === 'user' ? 'none' : '1px solid rgba(255,255,255,0.08)',
                              fontSize: '0.9rem', lineHeight: '1.65', color: '#fff', whiteSpace: 'pre-wrap', wordBreak: 'break-word'
                            }}>
                              {msg.content}
                            </div>
                          </div>
                          <span style={{ fontSize: '0.72rem', color: '#6B7280', marginTop: '0.3rem', paddingLeft: msg.role === 'user' ? 0 : '2.3rem', paddingRight: msg.role === 'user' ? '2.3rem' : 0 }}>
                            {msg.timestamp?.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                          </span>
                        </div>
                      ))}
                      {chatLoading && (
                        <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
                          <div style={{ width: '30px', height: '30px', borderRadius: '50%', backgroundColor: '#0F3460', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                            <Bot size={15} color="#fff" />
                          </div>
                          <div style={{ padding: '0.9rem 1.25rem', backgroundColor: 'rgba(15,52,96,0.7)', borderRadius: '4px 16px 16px 16px', border: '1px solid rgba(255,255,255,0.08)' }}>
                            <div className="typing-dots"><span /><span /><span /></div>
                          </div>
                        </div>
                      )}
                      <div ref={chatEndRef} />
                    </div>

                    {/* Input bar */}
                    <div style={{ padding: '1.25rem', borderTop: '1px solid rgba(255,255,255,0.06)', display: 'flex', gap: '0.75rem', alignItems: 'center', flexShrink: 0 }}>
                      <input
                        value={chatInput}
                        onChange={e => setChatInput(e.target.value)}
                        onKeyDown={e => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); sendChatMessage(); } }}
                        placeholder="Ask anything — tasks, habits, schedule, risk, productivity..."
                        style={{ flex: 1, padding: '0.9rem 1.25rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.1)', borderRadius: '10px', color: '#fff', fontSize: '0.95rem', outline: 'none', fontFamily: 'var(--font-sans)' }}
                        onFocus={e => e.target.style.borderColor = 'rgba(232,69,69,0.5)'}
                        onBlur={e => e.target.style.borderColor = 'rgba(255,255,255,0.1)'}
                      />
                      <button
                        onClick={sendChatMessage}
                        disabled={!chatInput.trim() || chatLoading}
                        className="btn-primary"
                        style={{ padding: '0.9rem 1.4rem', display: 'flex', alignItems: 'center', gap: '0.5rem', opacity: !chatInput.trim() || chatLoading ? 0.5 : 1, cursor: !chatInput.trim() || chatLoading ? 'not-allowed' : 'pointer' }}
                      >
                        {chatLoading ? <Loader2 size={18} className="spin" /> : <Send size={18} />}
                        Send
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* ── SETTINGS TAB ── */}
              {activeTab === 'Settings' && (
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '2rem' }}>
                  {/* Left Column: Client Config & Keys */}
                  <div className="glass-card" style={{ padding: '2rem' }}>
                    <h3 style={{ fontSize: '1.4rem', color: '#fff', marginBottom: '1.5rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                      <Settings size={20} color="#E84545" /> Configurations & Security
                    </h3>

                    <div style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
                      <div>
                        <label style={{ display: 'block', fontSize: '0.85rem', color: '#9CA3AF', marginBottom: '0.4rem' }}>Google Client ID</label>
                        <input type="text" readOnly value="rugged-scion-482805-u1.apps.googleusercontent.com" style={{ width: '100%', padding: '0.75rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '6px', color: '#9CA3AF', fontSize: '0.85rem' }} />
                      </div>

                      <div>
                        <label style={{ display: 'block', fontSize: '0.85rem', color: '#9CA3AF', marginBottom: '0.4rem' }}>AES Encrypt Key</label>
                        <input type="password" readOnly value="••••••••••••••••" style={{ width: '100%', padding: '0.75rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '6px', color: '#9CA3AF', fontSize: '0.85rem' }} />
                      </div>

                      <div>
                        <label style={{ display: 'block', fontSize: '0.85rem', color: '#9CA3AF', marginBottom: '0.4rem' }}>
                          Gemini API Key (for AI Chat)
                          <span style={{ marginLeft: '0.5rem', fontSize: '0.72rem', color: '#10B981' }}>Configured in frontend/.env.local</span>
                        </label>
                        <input type="password" readOnly value={import.meta.env.VITE_GEMINI_API_KEY ? '••••••••••••••••' : 'Not configured'} style={{ width: '100%', padding: '0.75rem', backgroundColor: '#1A1A2E', border: `1px solid ${import.meta.env.VITE_GEMINI_API_KEY ? 'rgba(16,185,129,0.3)' : 'rgba(232,69,69,0.3)'}`, borderRadius: '6px', color: import.meta.env.VITE_GEMINI_API_KEY ? '#10B981' : '#E84545', fontSize: '0.85rem' }} />
                      </div>

                      <div>
                        <label style={{ display: 'block', fontSize: '0.85rem', color: '#9CA3AF', marginBottom: '0.4rem' }}>Calendar Scopes</label>
                        <div style={{ display: 'flex', gap: '1rem', marginTop: '0.25rem' }}>
                          <label style={{ color: '#fff', fontSize: '0.85rem', display: 'flex', alignItems: 'center', gap: '0.4rem' }}>
                            <input type="checkbox" defaultChecked disabled /> calendar.readonly
                          </label>
                          <label style={{ color: '#fff', fontSize: '0.85rem', display: 'flex', alignItems: 'center', gap: '0.4rem' }}>
                            <input type="checkbox" defaultChecked disabled /> calendar.events
                          </label>
                        </div>
                      </div>
                    </div>
                  </div>

                  {/* Right Column: WhatsApp & Email Settings */}
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
                    {/* Preferences setup */}
                    <div className="glass-card" style={{ padding: '2rem' }}>
                      <h3 style={{ fontSize: '1.4rem', color: '#fff', marginBottom: '1.5rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <Bell size={20} color="#F59E0B" /> Notification Preferences
                      </h3>

                      <div style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
                        {/* WhatsApp section */}
                        <div style={{ padding: '1rem', backgroundColor: 'rgba(255,255,255,0.02)', border: '1px solid rgba(255,255,255,0.05)', borderRadius: '8px' }}>
                          <label style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', color: '#fff', fontWeight: '600', fontSize: '0.9rem', cursor: 'pointer', marginBottom: '0.75rem' }}>
                            <input
                              type="checkbox"
                              checked={whatsappEnabled}
                              onChange={e => setWhatsappEnabled(e.target.checked)}
                              style={{ width: '16px', height: '16px', cursor: 'pointer' }}
                            />
                            💬 Enable WhatsApp Reminders
                          </label>
                          {whatsappEnabled && (
                            <input
                              type="text"
                              value={userPhone}
                              onChange={e => setUserPhone(e.target.value)}
                              placeholder="e.g. +1234567890"
                              style={{ width: '100%', padding: '0.65rem 0.85rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.1)', borderRadius: '6px', color: '#fff', fontSize: '0.85rem' }}
                            />
                          )}
                        </div>

                        {/* Email section */}
                        <div style={{ padding: '1rem', backgroundColor: 'rgba(255,255,255,0.02)', border: '1px solid rgba(255,255,255,0.05)', borderRadius: '8px' }}>
                          <label style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', color: '#fff', fontWeight: '600', fontSize: '0.9rem', cursor: 'pointer', marginBottom: '0.75rem' }}>
                            <input
                              type="checkbox"
                              checked={emailEnabled}
                              onChange={e => setEmailEnabled(e.target.checked)}
                              style={{ width: '16px', height: '16px', cursor: 'pointer' }}
                            />
                            📧 Enable Email Reminders
                          </label>
                          {emailEnabled && (
                            <input
                              type="email"
                              value={userEmail}
                              onChange={e => setUserEmail(e.target.value)}
                              placeholder="e.g. ninja@lifesaver.com"
                              style={{ width: '100%', padding: '0.65rem 0.85rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.1)', borderRadius: '6px', color: '#fff', fontSize: '0.85rem' }}
                            />
                          )}
                        </div>

                        <button
                          onClick={handleSaveSettings}
                          className="btn-primary"
                          style={{ width: '100%', padding: '0.7rem' }}
                        >
                          Save Preferences
                        </button>

                      </div>
                    </div>

                    {/* Notification Tester */}
                    {(whatsappEnabled || emailEnabled) && (
                      <div className="glass-card" style={{ padding: '1.5rem' }}>
                        <h4 style={{ fontSize: '1.05rem', color: '#fff', marginBottom: '1rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                          <Zap size={16} color="#10B981" /> Test Live Reminders
                        </h4>
                        <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'center' }}>
                          <input
                            type="text"
                            value={testMessage}
                            onChange={e => setTestMessage(e.target.value)}
                            placeholder="Type test notification message..."
                            style={{ flex: 1, padding: '0.6rem 0.8rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '6px', color: '#fff', fontSize: '0.85rem' }}
                          />
                          <button
                            onClick={handleTriggerTestNotification}
                            className="btn-secondary"
                            style={{ padding: '0.6rem 1rem', fontSize: '0.85rem', display: 'flex', alignItems: 'center', gap: '0.4rem', whiteSpace: 'nowrap' }}
                          >
                            <Send size={13} /> Send Test
                          </button>
                        </div>
                        {triggerStatus && (
                          <div style={{ fontSize: '0.78rem', color: '#10B981', marginTop: '0.5rem', fontWeight: '600' }}>
                            {triggerStatus}
                          </div>
                        )}
                      </div>
                    )}
                  </div>
                </div>
              )}
            </motion.div>
          </AnimatePresence>
        </main>
      </div>

      {/* ── PANIC MODE OVERLAY ── */}
      <AnimatePresence>
        {panicActive && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            style={{
              position: 'fixed', top: 0, left: 0, width: '100vw', height: '100vh',
              backgroundColor: '#1A1A2E', zIndex: 1000,
              display: 'grid', gridTemplateColumns: '1fr 1fr', padding: '2rem', gap: '2rem'
            }}
            className="pulse-panic-overlay"
          >
            {/* Left side: Rescue Agent streaming log */}
            <div style={{ display: 'flex', flexDirection: 'column', backgroundColor: '#16213E', border: '1px solid rgba(232,69,69,0.4)', borderRadius: '12px', padding: '1.5rem', overflow: 'hidden' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', borderBottom: '1px solid rgba(232,69,69,0.2)', paddingBottom: '1rem', marginBottom: '1rem' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
                  <ShieldAlert color="#E84545" className="pulse-panic" />
                  <div>
                    <h3 style={{ color: '#fff', fontSize: '1.25rem', fontWeight: '700', margin: 0 }}>Rescue Agent Active</h3>
                    <span style={{ color: '#E84545', fontSize: '0.75rem', fontWeight: '600' }}>GEMINI 2.0 AGENTIC LOOP</span>
                  </div>
                </div>
                <div style={{ backgroundColor: 'rgba(232,69,69,0.1)', color: '#E84545', padding: '0.5rem 1rem', borderRadius: '8px', fontWeight: '700', fontSize: '1.5rem', fontFamily: 'monospace' }}>
                  {formatTime(panicCountdown)}
                </div>
              </div>

              <div style={{ flex: 1, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: '0.75rem', paddingRight: '0.5rem' }}>
                {panicLogs.map((log) => (
                  <motion.div
                    key={log.id}
                    initial={{ opacity: 0, x: -10 }}
                    animate={{ opacity: 1, x: 0 }}
                    style={{ display: 'flex', gap: '0.75rem', fontSize: '0.9rem' }}
                  >
                    <span style={{ color: '#E84545', fontWeight: '600', flexShrink: 0 }}>[{log.time}]</span>
                    <span style={{ color: '#fff' }}>{log.text}</span>
                  </motion.div>
                ))}
                {panicRescueStatus !== 'ACTIVE' && panicLogs.length < 9 && (
                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', color: '#9CA3AF', fontSize: '0.9rem' }}>
                    <RefreshCw size={14} className="spin" />
                    <span>Agent is analyzing...</span>
                  </div>
                )}
              </div>

              <div style={{ borderTop: '1px solid rgba(255,255,255,0.05)', paddingTop: '1rem', display: 'flex', gap: '1rem' }}>
                <button
                  onClick={() => setPanicActive(false)}
                  className="btn-secondary"
                  style={{ flex: 1 }}
                >
                  Exit Panic Mode
                </button>
                <button
                  onClick={() => { setChatOpen(true); setActiveTab('AI Chat'); setPanicActive(false); setChatInput('I\'m in panic mode for a critical deadline. Give me an emergency action plan!'); }}
                  className="btn-primary"
                  style={{ flex: 1, display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '0.5rem' }}
                >
                  <Bot size={16} /> Ask AI
                </button>
              </div>
            </div>

            {/* Right side: Action Plan */}
            <div style={{ display: 'flex', flexDirection: 'column', backgroundColor: '#16213E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '12px', padding: '1.5rem', overflow: 'hidden' }}>
              <div style={{ backgroundColor: 'rgba(232,69,69,0.1)', borderLeft: '4px solid #E84545', padding: '1rem', borderRadius: '8px', marginBottom: '1.5rem', fontSize: '0.88rem', lineHeight: '1.4' }}>
                <strong style={{ color: '#E84545', display: 'block', marginBottom: '0.3rem' }}>💡 CRITICAL FOCUS ACTION PROTOCOL:</strong>
                <span style={{ color: '#E2E8F0' }}>
                  Do not multi-task. Focus entirely on the topmost unchecked subtask. We have automatically booked focus blocks on your Google Calendar. If the deadline is physically impossible, copy the extension email template in the <strong>Outreach Draft</strong> tab.
                </span>
              </div>

              <div style={{ display: 'flex', borderBottom: '1px solid rgba(255,255,255,0.1)', marginBottom: '1.5rem', gap: '0.5rem' }}>
                {[
                  { key: 'checklist', label: `Subtasks (${panicSubtasks.length})` },
                  { key: 'calendar', label: `Calendar (${panicCalendarEvents.length})` },
                  { key: 'email', label: 'Outreach Draft' }
                ].map(tab => (
                  <button
                    key={tab.key}
                    onClick={() => setPanicActiveTab(tab.key)}
                    style={{
                      padding: '0.75rem 1rem', color: panicActiveTab === tab.key ? '#fff' : '#9CA3AF',
                      borderBottom: panicActiveTab === tab.key ? '2px solid #E84545' : '2px solid transparent',
                      background: 'none', border: 'none', cursor: 'pointer', fontWeight: '600',
                      fontSize: '0.9rem', transition: 'all 0.2s'
                    }}
                  >
                    {tab.label}
                  </button>
                ))}
              </div>

              <div style={{ flex: 1, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: '1rem' }}>
                {panicSubtasks.length === 0 && panicRescueStatus === 'PLANNING' ? (
                  <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', height: '100%', color: '#9CA3AF', flex: 1, padding: '2rem 0' }}>
                    <Loader2 size={36} className="spin" style={{ marginBottom: '1rem', color: '#E84545' }} />
                    <p style={{ textAlign: 'center', margin: 0, fontSize: '0.95rem' }}>Generating Rescue Plan...</p>
                    <span style={{ fontSize: '0.75rem', color: '#6B7280', marginTop: '0.5rem', textAlign: 'center' }}>Analyzing tasks, blocking calendar, preparing outreach... (ready in ~5s)</span>
                  </div>
                ) : (
                  <>
                    {panicActiveTab === 'checklist' && (
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                        {panicSubtasks.length === 0 ? (
                          <p style={{ color: '#9CA3AF', fontSize: '0.9rem', textAlign: 'center', padding: '2rem' }}>No subtasks created for this task.</p>
                        ) : (
                          panicSubtasks.map(st => (
                            <div
                              key={st.id}
                              onClick={() => handleToggleSubtask(st)}
                              style={{
                                display: 'flex', alignItems: 'center', gap: '1rem', padding: '1rem',
                                backgroundColor: st.done ? 'rgba(16,185,129,0.05)' : 'rgba(255,255,255,0.02)',
                                border: st.done ? '1px solid #10B981' : '1px solid rgba(255,255,255,0.05)',
                                borderRadius: '8px', cursor: 'pointer', transition: 'var(--transition)'
                              }}
                            >
                              <div style={{ width: '20px', height: '20px', borderRadius: '4px', border: '2px solid', borderColor: st.done ? '#10B981' : '#9CA3AF', backgroundColor: st.done ? '#10B981' : 'transparent', display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                                {st.done && <Check size={14} color="#fff" />}
                              </div>
                              <div style={{ flex: 1 }}>
                                <span style={{ color: '#fff', textDecoration: st.done ? 'line-through' : 'none', fontWeight: '500', fontSize: '0.95rem', opacity: st.done ? 0.6 : 1 }}>
                                  {st.title}
                                </span>
                                <span style={{ display: 'block', fontSize: '0.75rem', color: '#9CA3AF', marginTop: '0.2rem' }}>
                                  ⏱️ Estimate: {st.minutes} mins
                                </span>
                              </div>
                            </div>
                          ))
                        )}
                      </div>
                    )}

                    {panicActiveTab === 'calendar' && (
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                        {panicCalendarEvents.length === 0 ? (
                          <div style={{ textAlign: 'center', padding: '2rem', color: '#9CA3AF', fontSize: '0.9rem' }}>
                            <p>No calendar slots scheduled.</p>
                            <span style={{ fontSize: '0.75rem', color: '#6B7280' }}>The agent determined no calendar intervention is needed.</span>
                          </div>
                        ) : (
                          panicCalendarEvents.map((evt, idx) => (
                            <div key={idx} style={{ padding: '1rem', backgroundColor: 'rgba(232,69,69,0.05)', border: '1px solid rgba(232,69,69,0.2)', borderRadius: '8px', display: 'flex', flexDirection: 'column', gap: '0.4rem' }}>
                              <span style={{ color: '#fff', fontWeight: '600', fontSize: '0.95rem' }}>📅 {evt.title}</span>
                              <span style={{ color: '#9CA3AF', fontSize: '0.8rem' }}>
                                ⏰ {evt.start ? new Date(evt.start).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : 'N/A'} - {evt.end ? new Date(evt.end).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : 'N/A'}
                              </span>
                              <span style={{ color: '#E84545', fontSize: '0.75rem', fontWeight: '600' }}>🔒 BLOCKED FOCUS SESSION</span>
                            </div>
                          ))
                        )}
                      </div>
                    )}

                    {panicActiveTab === 'email' && (
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem', height: '100%' }}>
                        {(!panicEmailDraft || panicEmailDraft.trim() === '') ? (
                          <div style={{ textAlign: 'center', padding: '2rem', color: '#9CA3AF', fontSize: '0.9rem' }}>
                            <p>No extension request email drafted.</p>
                            <span style={{ fontSize: '0.75rem', color: '#6B7280' }}>The agent determined you can complete this task before the deadline.</span>
                          </div>
                        ) : (
                          <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem', flex: 1 }}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                              <span style={{ color: '#9CA3AF', fontSize: '0.8rem' }}>Recommended Outreach Draft:</span>
                              <button
                                onClick={() => { navigator.clipboard.writeText(panicEmailDraft); }}
                                className="btn-secondary"
                                style={{ padding: '0.25rem 0.75rem', fontSize: '0.8rem' }}
                              >
                                Copy Draft
                              </button>
                            </div>
                            <textarea
                              readOnly value={panicEmailDraft}
                              style={{ width: '100%', flex: 1, minHeight: '200px', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.1)', borderRadius: '8px', color: '#fff', padding: '1rem', fontFamily: 'monospace', fontSize: '0.85rem', resize: 'none', lineHeight: '1.4' }}
                            />
                          </div>
                        )}
                      </div>
                    )}
                  </>
                )}
              </div>
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* ── NEW TASK MODAL ── */}
      <AnimatePresence>
        {showNewTaskModal && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            style={{ position: 'fixed', top: 0, left: 0, width: '100vw', height: '100vh', backgroundColor: 'rgba(26,26,46,0.85)', backdropFilter: 'blur(4px)', zIndex: 1100, display: 'flex', alignItems: 'center', justifyContent: 'center' }}
          >
            <motion.div
              initial={{ scale: 0.95, y: 15 }}
              animate={{ scale: 1, y: 0 }}
              exit={{ scale: 0.95, y: 15 }}
              style={{ width: '450px', backgroundColor: '#16213E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '12px', padding: '2rem', boxShadow: 'var(--shadow)' }}
            >
              <h3 style={{ color: '#fff', fontSize: '1.25rem', marginBottom: '1.5rem', fontWeight: '600' }}>Schedule New Task</h3>

              <form onSubmit={handleCreateTask} style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', color: '#9CA3AF', marginBottom: '0.5rem' }}>Task Title</label>
                  <input
                    type="text" required placeholder="e.g. Final CS Project Submission"
                    value={newTaskTitle} onChange={(e) => setNewTaskTitle(e.target.value)}
                    style={{ width: '100%', padding: '0.75rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '6px', color: '#fff' }}
                  />
                </div>

                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem' }}>
                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', color: '#9CA3AF', marginBottom: '0.5rem' }}>Category</label>
                    <select
                      value={newTaskCategory} onChange={(e) => setNewTaskCategory(e.target.value)}
                      style={{ width: '100%', padding: '0.75rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '6px', color: '#fff' }}
                    >
                      <option value="Work">Work</option>
                      <option value="Academics">Academics</option>
                      <option value="Personal">Personal</option>
                    </select>
                  </div>
                  <div>
                    <label style={{ display: 'block', fontSize: '0.85rem', color: '#9CA3AF', marginBottom: '0.5rem' }}>Est. Minutes</label>
                    <input
                      type="number" required value={newTaskEstMinutes}
                      onChange={(e) => setNewTaskEstMinutes(e.target.value)}
                      style={{ width: '100%', padding: '0.75rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '6px', color: '#fff' }}
                    />
                  </div>
                </div>

                <div>
                  <label style={{ display: 'block', fontSize: '0.85rem', color: '#9CA3AF', marginBottom: '0.5rem' }}>Deadline</label>
                  <input
                    type="datetime-local" required value={newTaskDeadline}
                    onChange={(e) => setNewTaskDeadline(e.target.value)}
                    style={{ width: '100%', padding: '0.75rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '6px', color: '#fff' }}
                  />
                </div>

                <div style={{ display: 'flex', gap: '1rem', marginTop: '1rem' }}>
                  <button type="button" onClick={() => setShowNewTaskModal(false)} className="btn-secondary" style={{ flex: 1 }}>Cancel</button>
                  <button type="submit" className="btn-primary" style={{ flex: 1 }}>Create & Sync</button>
                </div>
              </form>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* ── FLOATING AI CHATBOT BUBBLE ── */}
      <div style={{ position: 'fixed', bottom: '2rem', right: '2rem', zIndex: 1200 }}>
        <AnimatePresence>
          {chatOpen && (
            <motion.div
              initial={{ opacity: 0, scale: 0.92, y: 20 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.92, y: 20 }}
              transition={{ duration: 0.2, ease: 'easeOut' }}
              style={{
                position: 'absolute', bottom: '72px', right: 0, width: '380px', height: '530px',
                backgroundColor: '#16213E', border: '1px solid rgba(232,69,69,0.3)',
                borderRadius: '18px', boxShadow: '0 24px 70px -8px rgba(0,0,0,0.9)',
                display: 'flex', flexDirection: 'column', overflow: 'hidden'
              }}
            >
              {/* Chat header */}
              <div style={{ background: 'linear-gradient(135deg, #E84545 0%, #0F3460 100%)', padding: '1rem 1.25rem', display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexShrink: 0 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
                  <div style={{ width: '34px', height: '34px', borderRadius: '50%', backgroundColor: 'rgba(255,255,255,0.2)', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                    <Bot size={18} color="#fff" />
                  </div>
                  <div>
                    <p style={{ color: '#fff', fontWeight: '700', fontSize: '0.95rem', margin: 0 }}>LifeSaver AI</p>
                    <span style={{ color: 'rgba(255,255,255,0.65)', fontSize: '0.72rem' }}>Gemini-powered · Context-aware</span>
                  </div>
                </div>
                <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'center' }}>
                  <button
                    onClick={() => setActiveTab('AI Chat')}
                    style={{ background: 'rgba(255,255,255,0.1)', border: 'none', cursor: 'pointer', color: 'rgba(255,255,255,0.8)', padding: '0.3rem 0.6rem', borderRadius: '6px', fontSize: '0.72rem', fontWeight: '600' }}
                  >
                    Full View
                  </button>
                  <button onClick={() => setChatOpen(false)} style={{ background: 'none', border: 'none', cursor: 'pointer', color: 'rgba(255,255,255,0.7)', display: 'flex', alignItems: 'center', padding: '0.25rem' }}>
                    <X size={20} />
                  </button>
                </div>
              </div>

              {/* Quick prompts */}
              <div style={{ padding: '0.6rem 0.75rem', borderBottom: '1px solid rgba(255,255,255,0.06)', display: 'flex', gap: '0.4rem', flexWrap: 'wrap', flexShrink: 0, backgroundColor: 'rgba(15,52,96,0.2)' }}>
                {['What to do first?', 'Suggest a habit', 'My risk level', 'Plan today'].map(prompt => (
                  <button
                    key={prompt}
                    onClick={() => setChatInput(prompt)}
                    style={{ fontSize: '0.7rem', padding: '0.25rem 0.6rem', backgroundColor: 'rgba(232,69,69,0.1)', border: '1px solid rgba(232,69,69,0.25)', borderRadius: '20px', color: '#FF6B6B', cursor: 'pointer', whiteSpace: 'nowrap', transition: 'all 0.2s' }}
                  >
                    {prompt}
                  </button>
                ))}
              </div>

              {/* Messages */}
              <div style={{ flex: 1, overflowY: 'auto', padding: '1rem', display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                {chatMessages.map(msg => (
                  <div key={msg.id} style={{ display: 'flex', flexDirection: 'column', alignItems: msg.role === 'user' ? 'flex-end' : 'flex-start' }}>
                    <div style={{
                      maxWidth: '87%', padding: '0.7rem 0.95rem',
                      borderRadius: msg.role === 'user' ? '16px 16px 4px 16px' : '4px 16px 16px 16px',
                      backgroundColor: msg.role === 'user' ? '#E84545' : 'rgba(15,52,96,0.8)',
                      border: msg.role === 'user' ? 'none' : '1px solid rgba(255,255,255,0.07)',
                      fontSize: '0.82rem', lineHeight: '1.55', color: '#fff', whiteSpace: 'pre-wrap', wordBreak: 'break-word'
                    }}>
                      {msg.content}
                    </div>
                    <span style={{ fontSize: '0.67rem', color: '#6B7280', marginTop: '0.15rem' }}>
                      {msg.timestamp?.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                    </span>
                  </div>
                ))}
                {chatLoading && (
                  <div style={{ display: 'flex', alignItems: 'center' }}>
                    <div style={{ padding: '0.7rem 0.95rem', backgroundColor: 'rgba(15,52,96,0.8)', borderRadius: '4px 16px 16px 16px', border: '1px solid rgba(255,255,255,0.07)' }}>
                      <div className="typing-dots"><span /><span /><span /></div>
                    </div>
                  </div>
                )}
                <div ref={chatEndRef} />
              </div>

              {/* Input */}
              <div style={{ padding: '0.75rem', borderTop: '1px solid rgba(255,255,255,0.06)', display: 'flex', gap: '0.5rem', alignItems: 'center', flexShrink: 0 }}>
                <input
                  value={chatInput}
                  onChange={e => setChatInput(e.target.value)}
                  onKeyDown={e => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); sendChatMessage(); } }}
                  placeholder="Ask about tasks, habits, schedule..."
                  style={{ flex: 1, padding: '0.6rem 0.85rem', backgroundColor: '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '8px', color: '#fff', fontSize: '0.82rem', outline: 'none', fontFamily: 'var(--font-sans)' }}
                />
                <button
                  onClick={sendChatMessage}
                  disabled={!chatInput.trim() || chatLoading}
                  style={{ padding: '0.6rem 0.85rem', backgroundColor: chatInput.trim() && !chatLoading ? '#E84545' : '#1A1A2E', border: '1px solid rgba(255,255,255,0.08)', borderRadius: '8px', cursor: chatInput.trim() && !chatLoading ? 'pointer' : 'default', display: 'flex', alignItems: 'center', justifyContent: 'center', transition: 'all 0.2s', flexShrink: 0 }}
                >
                  {chatLoading ? <Loader2 size={15} className="spin" color="#9CA3AF" /> : <Send size={15} color={chatInput.trim() ? '#fff' : '#6B7280'} />}
                </button>
              </div>
            </motion.div>
          )}
        </AnimatePresence>

        {/* Floating button */}
        <motion.button
          onClick={() => setChatOpen(prev => !prev)}
          whileHover={{ scale: 1.08 }}
          whileTap={{ scale: 0.94 }}
          style={{
            width: '58px', height: '58px', borderRadius: '50%',
            background: 'linear-gradient(135deg, #E84545 0%, #0F3460 100%)',
            border: 'none', cursor: 'pointer', display: 'flex', alignItems: 'center',
            justifyContent: 'center', boxShadow: '0 4px 24px rgba(232,69,69,0.5)',
            position: 'relative'
          }}
        >
          <AnimatePresence mode="wait">
            {chatOpen
              ? <motion.div key="x" initial={{ rotate: -90, opacity: 0 }} animate={{ rotate: 0, opacity: 1 }} exit={{ rotate: 90, opacity: 0 }} transition={{ duration: 0.15 }}>
                <X size={23} color="#fff" />
              </motion.div>
              : <motion.div key="chat" initial={{ rotate: 90, opacity: 0 }} animate={{ rotate: 0, opacity: 1 }} exit={{ rotate: -90, opacity: 0 }} transition={{ duration: 0.15 }}>
                <MessageSquare size={23} color="#fff" />
              </motion.div>
            }
          </AnimatePresence>
          {!chatOpen && (
            <span style={{ position: 'absolute', top: '3px', right: '3px', width: '11px', height: '11px', backgroundColor: '#10B981', borderRadius: '50%', border: '2px solid #1A1A2E' }} />
          )}
        </motion.button>
      </div>
    </div>
  );
}

export default App;
