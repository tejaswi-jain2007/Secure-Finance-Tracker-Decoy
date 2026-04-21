/**
 * Finance Tracker - 1:1 Android Parity
 * Floating navigation, Embla carousel dashboard, letter circle categories, and analytics goals.
 */

import { useState, useEffect, useCallback } from 'react';
import useEmblaCarousel from 'embla-carousel-react';
import {
  Settings,
  List,
  Target,
  Home,
  Plus,
  Trash2,
  Edit,
  CalendarRange,
} from 'lucide-react';
import { PieChart, Pie, Cell, ResponsiveContainer, Legend, Tooltip } from 'recharts';
import { Button } from '../components/ui/button';
import { Input } from '../components/ui/input';
import { Label } from '../components/ui/label';
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
  DialogFooter,
} from '../components/ui/dialog';
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '../components/ui/select';
import { SecureStorage, FinancialEntry } from '../utils/storage';

interface FinanceTrackerProps {
  onPanic: () => void;
}

const CATEGORIES = [
  'Food',
  'Transport',
  'Shopping',
  'Home',
  'Health',
  'Technology',
  'Other',
];

export function FinanceTracker({ onPanic }: FinanceTrackerProps) {
  const [entries, setEntries] = useState<FinancialEntry[]>([]);
  const [activeTab, setActiveTab] = useState('DASHBOARD');
  const [showAddDialog, setShowAddDialog] = useState(false);
  const [showSettingsDialog, setShowSettingsDialog] = useState(false);
  const [showEditGoalsDialog, setShowEditGoalsDialog] = useState(false);
  const [passwordTime, setPasswordTime] = useState('03:33');

  // Form state
  const [description, setDescription] = useState('');
  const [amount, setAmount] = useState('');
  const [type, setType] = useState<'income' | 'expense' | 'savings'>('expense');
  const [category, setCategory] = useState('Other');
  const [date, setDate] = useState(new Date().toISOString().split('T')[0]);

  // Goals state
  const [expenseLimit, setExpenseLimit] = useState(500);
  const [savingsGoal, setSavingsGoal] = useState(200);

  // Load data on mount
  useEffect(() => {
    loadData();
    // In a real app we'd load goals from storage too.
    const savedExpense = localStorage.getItem('expenseLimit');
    if (savedExpense) setExpenseLimit(Number(savedExpense));
    const savedSavings = localStorage.getItem('savingsGoal');
    if (savedSavings) setSavingsGoal(Number(savedSavings));
  }, []);

  const loadData = async () => {
    try {
      const data = await SecureStorage.load();
      setEntries(data.entries);
      setPasswordTime(data.passwordTime);
    } catch (error) {
      console.error('Failed to load data:', error);
    }
  };

  const handleAddEntry = async () => {
    if (!description || !amount) return;
    try {
      await SecureStorage.addEntry({
        date,
        description,
        amount: parseFloat(amount),
        type,
        category: category,
      });
      await loadData();
      resetForm();
      setShowAddDialog(false);
    } catch (error) {
      console.error('Failed to add entry:', error);
    }
  };

  const handleDeleteEntry = async (id: string) => {
    try {
      await SecureStorage.deleteEntry(id);
      await loadData();
    } catch (error) {
      console.error('Failed to delete entry:', error);
    }
  };

  const handleUpdatePasswordTime = async () => {
    try {
      await SecureStorage.updatePasswordTime(passwordTime);
      setShowSettingsDialog(false);
    } catch (error) {
      console.error('Failed to update password time:', error);
    }
  };

  const resetForm = () => {
    setDescription('');
    setAmount('');
    setType('expense');
    setCategory('Other');
    setDate(new Date().toISOString().split('T')[0]);
  };

  const wipeAllData = async () => {
    for (const en of entries) {
      SecureStorage.deleteEntry(en.id);
    }
    setEntries([]);
    alert('All transactions wiped to 0!');
  };

  const calculateTotals = () => {
    const income = entries
      .filter(e => e.type === 'income')
      .reduce((sum, e) => sum + e.amount, 0);
    const expenses = entries
      .filter(e => e.type === 'expense')
      .reduce((sum, e) => sum + e.amount, 0);
    const savings = entries
      .filter(e => e.type === 'savings')
      .reduce((sum, e) => sum + e.amount, 0);
    const net = income - (expenses + savings);

    return { income, expenses, savings, net };
  };

  const totals = calculateTotals();

  const formatCurrency = (val: number) => {
    return '₹' + val.toFixed(2);
  };

  return (
    <div className="h-full flex flex-col" style={{ background: 'linear-gradient(180deg, #1e1e1e 0%, #0a0a0a 100%)' }}>
      {/* Top Bar matching Android */}
      <div className="p-6 flex flex-row items-center justify-between">
        <div className="flex flex-col">
          <span className="text-[12px] text-white/60">Welcome Back</span>
          <span className="text-[26px] text-white font-semibold tracking-wide">ShadowSafe</span>
        </div>
        <Button
          onClick={onPanic}
          className="bg-red-500/20 text-red-500 hover:bg-red-500/30 font-bold shadow-none border-none py-2 px-4 rounded-xl"
        >
          PANIC
        </Button>
      </div>

      {/* Main Content Area */}
      <div className="flex-1 overflow-y-auto pb-28 relative">
        {activeTab === 'DASHBOARD' && (
          <DashboardTab 
            totals={totals} 
            entries={entries} 
            formatCurrency={formatCurrency}
            onDelete={handleDeleteEntry} />
        )}
        {activeTab === 'TRANSACTIONS' && (
          <TransactionsTab 
            entries={entries} 
            formatCurrency={formatCurrency}
            onDelete={handleDeleteEntry} />
        )}
        {activeTab === 'ANALYTICS' && (
          <GoalsTab 
            totals={totals}
            entries={entries}
            expenseLimit={expenseLimit}
            savingsGoal={savingsGoal}
            formatCurrency={formatCurrency}
            onEditClick={() => setShowEditGoalsDialog(true)}
          />
        )}
        {activeTab === 'SETTINGS' && (
          <SettingsTab 
            onChangePassword={() => setShowSettingsDialog(true)}
            onClearData={wipeAllData}
          />
        )}
      </div>

      {/* Floating Action Button */}
      <Button
        onClick={() => setShowAddDialog(true)}
        className="fixed bottom-32 right-8 w-14 h-14 rounded-3xl bg-[#10b981] hover:bg-[#059669] text-white shadow-xl flex items-center justify-center p-0"
      >
        <Plus className="w-8 h-8" />
      </Button>

      {/* Floating Bottom Nav */}
      <div className="absolute bottom-6 left-8 right-8">
        <div className="flex flex-row bg-[#1e1e1e]/95 backdrop-blur-md rounded-full border border-white/10 px-5 py-3 items-center justify-between shadow-2xl">
          {[
            { id: 'DASHBOARD', Icon: Home },
            { id: 'TRANSACTIONS', Icon: List },
            { id: 'ANALYTICS', Icon: Target }, // Used Target instead of DateRange for similarity
            { id: 'SETTINGS', Icon: Settings }
          ].map((tab) => {
            const isActive = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                onClick={() => setActiveTab(tab.id)}
                className="p-2 transition-all rounded-full flex items-center justify-center"
              >
                <tab.Icon
                  className={`w-7 h-7 ${isActive ? 'text-[#10b981]' : 'text-gray-400/60'}`}
                />
              </button>
            )
          })}
        </div>
      </div>

      {/* Add Dialog */}
      <Dialog open={showAddDialog} onOpenChange={setShowAddDialog}>
        <DialogContent className="sm:max-w-md bg-[#1a1a1a] text-white border-gray-800">
          <DialogHeader>
            <DialogTitle>Add Transaction</DialogTitle>
          </DialogHeader>
          <div className="space-y-4 py-4">
            <div>
              <Label className="text-gray-400">Type</Label>
              <Select value={type} onValueChange={(v: any) => setType(v)}>
                <SelectTrigger className="bg-black border-gray-800 text-white mt-2">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent className="bg-[#1a1a1a] border-gray-800 text-white">
                  <SelectItem value="income">Income</SelectItem>
                  <SelectItem value="expense">Expense</SelectItem>
                  <SelectItem value="savings">Savings</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div>
              <Label className="text-gray-400">Category</Label>
              <Select value={category} onValueChange={setCategory}>
                <SelectTrigger className="bg-black border-gray-800 text-white mt-2">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent className="bg-[#1a1a1a] border-gray-800 text-white">
                  {CATEGORIES.map(cat => (
                    <SelectItem key={cat} value={cat}>{cat}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div>
              <Label className="text-gray-400">Description</Label>
              <Input
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                className="bg-black border-gray-800 text-white mt-2"
              />
            </div>
            <div>
              <Label className="text-gray-400">Amount (₹)</Label>
              <Input
                type="number"
                value={amount}
                onChange={(e) => setAmount(e.target.value)}
                className="bg-black border-gray-800 text-white mt-2"
              />
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setShowAddDialog(false)} className="border-gray-800 bg-transparent text-white">Cancel</Button>
            <Button onClick={handleAddEntry} className="bg-[#10b981] hover:bg-[#059669] text-white">Add</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Settings Dialog */}
      <Dialog open={showSettingsDialog} onOpenChange={setShowSettingsDialog}>
        <DialogContent className="sm:max-w-md bg-[#1a1a1a] text-white border-gray-800">
          <DialogHeader>
            <DialogTitle>Security Settings</DialogTitle>
          </DialogHeader>
          <div className="space-y-4 py-4">
            <Label className="text-gray-400">Password Time</Label>
            <Input
              type="time"
              value={passwordTime}
              onChange={(e) => setPasswordTime(e.target.value)}
              className="bg-black border-gray-800 text-white mt-2"
            />
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setShowSettingsDialog(false)} className="border-gray-800 bg-transparent text-white">Cancel</Button>
            <Button onClick={handleUpdatePasswordTime} className="bg-[#10b981] hover:bg-[#059669] text-white">Save</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Edit Goals Dialog */}
      <Dialog open={showEditGoalsDialog} onOpenChange={setShowEditGoalsDialog}>
        <DialogContent className="sm:max-w-md bg-[#1e1e1e] text-white border-none">
          <DialogHeader>
            <DialogTitle>Set Financial Goals</DialogTitle>
          </DialogHeader>
          <div className="space-y-4 py-4">
            <div>
              <Label className="text-gray-400">Expense Limit (₹)</Label>
              <Input
                type="number"
                value={expenseLimit}
                onChange={(e) => setExpenseLimit(Number(e.target.value))}
                className="bg-black border-gray-800 text-white mt-2"
              />
            </div>
            <div>
              <Label className="text-gray-400">Monthly Savings Goal (₹)</Label>
              <Input
                type="number"
                value={savingsGoal}
                onChange={(e) => setSavingsGoal(Number(e.target.value))}
                className="bg-black border-gray-800 text-white mt-2"
              />
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setShowEditGoalsDialog(false)} className="border-gray-800 bg-transparent text-white">Cancel</Button>
            <Button onClick={() => {
              localStorage.setItem('expenseLimit', expenseLimit.toString());
              localStorage.setItem('savingsGoal', savingsGoal.toString());
              setShowEditGoalsDialog(false);
            }} className="bg-[#10b981] hover:bg-[#059669] text-white">Save Goals</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}

function DashboardTab({ totals, entries, formatCurrency, onDelete }: any) {
  const [emblaRef] = useEmblaCarousel({ loop: false });

  const metrics = [
    { title: 'Total Net Worth', value: totals.net, colors: 'from-[#1E3A8A] to-[#111827]' },
    { title: 'Total Salary / Income', value: totals.income, colors: 'from-[#047857] to-[#111827]' },
    { title: 'Total Expenses', value: totals.expenses, colors: 'from-[#991B1B] to-[#111827]' },
    { title: 'Total Savings', value: totals.savings, colors: 'from-[#5B21B6] to-[#111827]' },
  ];

  return (
    <div className="flex flex-col w-full h-full">
      {/* Horizontal Pager for Metrics */}
      <div className="w-full mt-4 mb-6 cursor-grab active:cursor-grabbing" ref={emblaRef}>
        <div className="flex ml-6">
          {metrics.map((metric, idx) => (
            <div key={idx} className="flex-[0_0_85%] min-w-0 pr-4">
              <div className={`w-full h-[220px] bg-gradient-to-br ${metric.colors} rounded-3xl border border-white/10 p-6 flex flex-col justify-between shadow-lg`}>
                <span className="text-sm text-white/70">{metric.title}</span>
                <span className="text-[42px] text-white font-bold tracking-tight">
                  {formatCurrency(metric.value)}
                </span>
                <span className="text-xs text-white/50">Live Tracker</span>
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* Cashflow Analytics */}
      <div className="px-6 mb-8">
        <h3 className="text-white font-semibold text-lg mb-4">Cashflow Analytics</h3>
        <div className="w-full h-[140px] bg-[#151515] rounded-[20px] p-4 relative overflow-hidden flex items-end">
          <svg className="w-full h-full absolute top-0 left-0" preserveAspectRatio="none" viewBox="0 0 100 100">
            <path
              d="M0 80 C 25 90, 50 20, 75 40 C 85 50, 95 10, 100 30 L 100 100 L 0 100 Z"
              fill="rgba(16, 185, 129, 0.2)"
            />
            <path
              d="M0 80 C 25 90, 50 20, 75 40 C 85 50, 95 10, 100 30"
              fill="none"
              stroke="#10b981"
              strokeWidth="3"
            />
          </svg>
        </div>
      </div>

      {/* Recent Transactions */}
      <div className="px-6 pb-6">
        <h3 className="text-white font-semibold text-lg mb-4">Recent Transactions</h3>
        <div className="flex flex-col gap-4">
          {entries.slice(-7).reverse().map((tx: any) => (
            <TransactionItem key={tx.id} tx={tx} format={formatCurrency} onDelete={onDelete} />
          ))}
        </div>
      </div>
    </div>
  );
}

function TransactionsTab({ entries, formatCurrency, onDelete }: any) {
  return (
    <div className="px-6 py-4 flex flex-col gap-4">
      <h3 className="text-white font-medium text-lg">All Transactions</h3>
      {entries.slice().reverse().map((tx: any) => (
        <TransactionItem key={tx.id} tx={tx} format={formatCurrency} onDelete={onDelete} />
      ))}
      {entries.length === 0 && (
        <div className="text-center text-gray-500 mt-12 py-8">
          No transactions found.
        </div>
      )}
    </div>
  );
}

function GoalsTab({ totals, expenseLimit, savingsGoal, formatCurrency, entries, onEditClick }: any) {
  const expenseRatio = Math.min(totals.expenses / Math.max(1, expenseLimit), 1);
  const isOverLimit = totals.expenses > expenseLimit;
  const savingsRatio = Math.min(totals.savings / Math.max(1, savingsGoal), 1);
  const savingsRemaining = Math.max(savingsGoal - totals.savings, 0);

  // Calculate category breakdown for expenses
  const getCategoryData = () => {
    const categories: { [key: string]: number } = {};
    
    entries.forEach((entry: any) => {
      if (entry.type === 'expense') {
        categories[entry.category] = (categories[entry.category] || 0) + entry.amount;
      }
    });

    // If no data, return placeholder data with 0 amounts
    if (Object.keys(categories).length === 0) {
      return [
        { name: 'Food', value: 0 },
        { name: 'Transport', value: 0 },
        { name: 'Shopping', value: 0 },
        { name: 'Home', value: 0 },
        { name: 'Health', value: 0 },
        { name: 'Technology', value: 0 },
        { name: 'Other', value: 0 },
      ];
    }

    return Object.entries(categories).map(([name, value]) => ({
      name,
      value: Math.round(value * 100) / 100,
    }));
  };

  // Calculate category breakdown for all transactions
  const getAllCategoryData = () => {
    const categories: { [key: string]: number } = {};
    
    entries.forEach((entry: any) => {
      categories[entry.category] = (categories[entry.category] || 0) + entry.amount;
    });

    // If no data, return placeholder data
    if (Object.keys(categories).length === 0) {
      return [
        { name: 'Food', value: 0 },
        { name: 'Transport', value: 0 },
        { name: 'Shopping', value: 0 },
        { name: 'Home', value: 0 },
        { name: 'Health', value: 0 },
        { name: 'Technology', value: 0 },
        { name: 'Other', value: 0 },
      ];
    }

    return Object.entries(categories).map(([name, value]) => ({
      name,
      value: Math.round(value * 100) / 100,
    }));
  };

  const categoryExpenseData = getCategoryData();
  const categoryAllData = getAllCategoryData();

  const COLORS = [
    '#10b981', '#f59e0b', '#ef4444', '#8b5cf6', '#06b6d4', '#ec4899', '#14b8a6',
    '#6366f1', '#d97706', '#dc2626', '#7c3aed', '#0891b2', '#be123c', '#059669',
  ];

  const CustomTooltip = ({ active, payload }: any) => {
    if (active && payload && payload.length) {
      return (
        <div className="bg-[#0a0a0a] border border-gray-700 rounded p-2">
          <p className="text-white text-sm">{payload[0].name}</p>
          <p className="text-[#10b981] text-sm font-semibold">	₹{payload[0].value.toFixed(2)}</p>
        </div>
      );
    }
    return null;
  };

  return (
    <div className="px-6 py-4 flex flex-col gap-6">
      <div className="flex w-full justify-between items-center mb-6">
        <h2 className="text-[22px] font-bold text-white">Financial Goals & Analysis</h2>
        <Button variant="ghost" onClick={onEditClick} className="text-gray-400 hover:text-white hover:bg-transparent px-2">
          <Edit className="w-5 h-5" />
        </Button>
      </div>

      <div className="w-full bg-[#151515] rounded-2xl p-5">
        <div className="flex justify-between w-full mb-2">
          <span className="text-sm text-white/70">Expense Limit</span>
          {isOverLimit && <span className="text-xs font-bold text-red-500">Limit Exceeded!</span>}
        </div>
        <div className="flex justify-between items-end mb-4">
          <span className={`text-[28px] font-bold ${isOverLimit ? 'text-red-500' : 'text-white'}`}>
            {formatCurrency(totals.expenses)}
          </span>
          <span className="text-sm text-gray-500 tracking-wider">/ {formatCurrency(expenseLimit)}</span>
        </div>
        <div className="w-full bg-[#333] h-2 rounded-full overflow-hidden">
          <div 
            className={`h-full rounded-full ${isOverLimit ? 'bg-red-500' : 'bg-[#f59e0b]'}`}
            style={{ width: `${expenseRatio * 100}%` }}
          />
        </div>
      </div>

      <div className="w-full bg-[#151515] rounded-2xl p-5">
        <span className="text-sm text-white/70 mb-2 block">Monthly Savings Goal</span>
        <div className="flex justify-between items-end mb-2">
          <span className="text-[28px] font-bold text-[#10b981]">
            {formatCurrency(totals.savings)}
          </span>
          <span className="text-sm text-gray-500 tracking-wider">/ {formatCurrency(savingsGoal)}</span>
        </div>
        {savingsRemaining > 0 ? (
          <span className="text-xs text-[#10b981]/80 block mb-4">
            Save {formatCurrency(savingsRemaining)} more to reach your target!
          </span>
        ) : (
          <span className="text-xs font-bold text-[#10b981] block mb-4">
            Goal Achieved! You are saving like a pro.
          </span>
        )}
        <div className="w-full bg-[#333] h-2 rounded-full overflow-hidden">
          <div 
            className="h-full rounded-full bg-[#10b981]"
            style={{ width: `${savingsRatio * 100}%` }}
          />
        </div>
      </div>

      {/* Category Breakdown - Expenses Only */}
      <div className="w-full bg-[#151515] rounded-2xl p-5">
        <h3 className="text-white font-semibold text-lg mb-4">Expense Categories Breakdown</h3>
        <ResponsiveContainer width="100%" height={300}>
          <PieChart>
            <Pie
              data={categoryExpenseData}
              cx="50%"
              cy="50%"
              labelLine={false}
              label={({ name, value }) => `${name}: ₹${value.toFixed(2)}`}
              outerRadius={100}
              fill="#8884d8"
              dataKey="value"
            >
              {categoryExpenseData.map((entry, index) => (
                <Cell key={`cell-${index}`} fill={COLORS[index % COLORS.length]} />
              ))}
            </Pie>
            <Tooltip content={<CustomTooltip />} />
          </PieChart>
        </ResponsiveContainer>
        {entries.filter((e: any) => e.type === 'expense').length === 0 && (
          <div className="text-center text-gray-500 text-sm mt-4">
            No expense data available. Start adding expenses to see the breakdown.
          </div>
        )}
      </div>

      {/* Category Breakdown - All Transactions */}
      <div className="w-full bg-[#151515] rounded-2xl p-5 mb-6">
        <h3 className="text-white font-semibold text-lg mb-4">All Categories Breakdown</h3>
        <ResponsiveContainer width="100%" height={300}>
          <PieChart>
            <Pie
              data={categoryAllData}
              cx="50%"
              cy="50%"
              labelLine={false}
              label={({ name, value }) => `${name}: ₹${value.toFixed(2)}`}
              outerRadius={100}
              fill="#8884d8"
              dataKey="value"
            >
              {categoryAllData.map((entry, index) => (
                <Cell key={`cell-${index}`} fill={COLORS[index % COLORS.length]} />
              ))}
            </Pie>
            <Tooltip content={<CustomTooltip />} />
          </PieChart>
        </ResponsiveContainer>
        {entries.length === 0 && (
          <div className="text-center text-gray-500 text-sm mt-4">
            No transaction data available. Start adding transactions to see the breakdown.
          </div>
        )}
      </div>
    </div>
  );
}

function SettingsTab({ onChangePassword, onClearData }: any) {
  return (
    <div className="px-6 py-4 flex flex-col gap-6">
      <div>
        <h3 className="text-lg font-medium text-white mb-4">Security Settings</h3>
        <Button onClick={onChangePassword} className="w-full bg-[#1a1a1a] hover:bg-[#222] text-white h-12 shadow-none border-none">
          Change Password Time
        </Button>
      </div>

      <div>
        <h3 className="text-lg font-medium text-white mb-4">Data Tools</h3>
        <Button className="w-full bg-[#1a1a1a] hover:bg-[#222] text-[#10b981] h-12 shadow-none border-none mb-4" onClick={() => alert("Simulated Sync")}>
          Sync Historical SMS Transactions
        </Button>
        <Button onClick={onClearData} className="w-full bg-red-500/15 hover:bg-red-500/25 text-red-500 h-12 shadow-none border-none">
          Wipe All Data (Reset to 0)
        </Button>
      </div>
    </div>
  );
}

// Subcomponent for reuse
function TransactionItem({ tx, format, onDelete }: any) {
  const isPositive = tx.type === 'income' || tx.type === 'savings';
  const prefix = isPositive ? '+' : '-';
  const colorClass = isPositive ? 'text-[#10b981]' : 'text-white';
  
  // Hash string to pick a color for the circle
  const colors = ['bg-[#F59E0B]', 'bg-[#3B82F6]', 'bg-[#8B5CF6]', 'bg-[#EC4899]', 'bg-[#10B981]'];
  const hash = Array.from(tx.category || 'O').reduce((acc: number, char: any) => acc + char.charCodeAt(0), 0);
  const bgColorClass = colors[Math.abs(hash) % colors.length];

  return (
    <div className="flex flex-row justify-between items-center py-2 relative group">
      <div className="flex flex-row items-center gap-4">
        <div className={`w-12 h-12 rounded-full ${bgColorClass} bg-opacity-20 flex justify-center items-center`}>
          <span className={`font-bold text-lg text-white`}>
            {(tx.category || 'O').charAt(0).toUpperCase()}
          </span>
        </div>
        <div className="flex flex-col">
          <span className="text-white font-medium text-[15px]">{tx.description}</span>
          <span className="text-xs text-gray-500 mt-1">{tx.date} • {tx.category || 'Other'}</span>
        </div>
      </div>
      <div className="flex items-center gap-3">
        <span className={`font-bold text-base ${colorClass}`}>
          {prefix}{format(tx.amount)}
        </span>
        <button onClick={() => onDelete(tx.id)} className="opacity-0 group-hover:opacity-100 transition-opacity">
          <Trash2 className="w-4 h-4 text-red-500" />
        </button>
      </div>
    </div>
  );
}
