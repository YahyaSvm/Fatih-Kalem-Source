using System;
using System.CodeDom.Compiler;
using System.Diagnostics;
using System.Diagnostics.CodeAnalysis;
using System.Reflection;
using System.Windows;
using System.Windows.Threading;
using Microsoft.VisualBasic.ApplicationServices;

namespace canvas;

public class Application : System.Windows.Application
{
	[SuppressMessage("Microsoft.Performance", "CA1811:AvoidUncalledPrivateCode")]
	[SuppressMessage("Microsoft.Performance", "CA1822:MarkMembersAsStatic")]
	internal AssemblyInfo Info
	{
		[DebuggerHidden]
		get
		{
			return new AssemblyInfo(Assembly.GetExecutingAssembly());
		}
	}

	public Application()
	{
		Module1.Splash1.Show(autoClose: false);
	}

	[DebuggerNonUserCode]
	[GeneratedCode("PresentationBuildTasks", "4.0.0.0")]
	public void InitializeComponent()
	{
		base.StartupUri = new Uri("MainWindow.xaml", UriKind.Relative);
	}

	[STAThread]
	[GeneratedCode("PresentationBuildTasks", "4.0.0.0")]
	public static void Main()
	{
		AppDomain.CurrentDomain.UnhandledException += delegate(object sender, System.UnhandledExceptionEventArgs e)
		{
			// Arka plan iş parçacığında: süreç kapanacak, en azından kaydet.
			WriteCrashLog(e.ExceptionObject as Exception ?? new Exception(Convert.ToString(e.ExceptionObject)));
		};
		try
		{
			UpgradeSettingsIfNeeded();
			Application application = new Application();
			application.DispatcherUnhandledException += OnDispatcherUnhandledException;
			application.InitializeComponent();
			application.Run();
		}
		catch (Exception ex)
		{
			string logPath = WriteCrashLog(ex);
			System.Windows.MessageBox.Show(
				"Fatih Kalem beklenmeyen bir hata nedeniyle kapandı.\n\nAyrıntılar şu dosyaya kaydedildi:\n" + logPath +
				"\n\nSorunu bildirmek için: https://github.com/YahyaSvm/Fatih-Kalem-Source/issues",
				"Fatih Kalem", MessageBoxButton.OK, MessageBoxImage.Error);
		}
	}

	private static DateTime lastErrorNotice = DateTime.MinValue;

	// Arayüzdeki beklenmeyen bir hata programı kapatmasın: Windows sürümünde
	// kaydetme olmadığından kapanma, tahtadaki tüm çizimlerin kaybı demektir.
	// Hata günlüğe yazılır, öğretmen en fazla dakikada bir kez uyarılır.
	private static void OnDispatcherUnhandledException(object sender, DispatcherUnhandledExceptionEventArgs e)
	{
		string logPath = WriteCrashLog(e.Exception);
		e.Handled = true;
		if ((DateTime.Now - lastErrorNotice).TotalSeconds < 60.0)
		{
			return;
		}
		lastErrorNotice = DateTime.Now;
		try
		{
			System.Windows.MessageBox.Show(
				"Beklenmeyen bir hata oluştu; çizimleriniz korunuyor ve çalışmaya devam edebilirsiniz.\n\nAyrıntılar: " + logPath,
				"Fatih Kalem", MessageBoxButton.OK, MessageBoxImage.Warning);
		}
		catch (Exception)
		{
		}
	}

	// ApplicationSettingsBase ayarları sürüme bağlı bir klasörde tutar; yeni
	// sürüme geçince favoriler, kalem, renk vb. sıfırlanmasın diye önceki
	// sürümün ayarları bir kez taşınır.
	private static void UpgradeSettingsIfNeeded()
	{
		try
		{
			string version = System.Reflection.Assembly.GetExecutingAssembly().GetName().Version.ToString();
			string dir = System.IO.Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Fatih Kalem");
			string marker = System.IO.Path.Combine(dir, "ayar-surumu.txt");
			string previous = System.IO.File.Exists(marker) ? System.IO.File.ReadAllText(marker).Trim() : "";
			if (previous == version)
			{
				return;
			}
			canvas.My.MySettingsProperty.Settings.Upgrade();
			canvas.My.MySettingsProperty.Settings.Save();
			System.IO.Directory.CreateDirectory(dir);
			System.IO.File.WriteAllText(marker, version);
		}
		catch (Exception ex)
		{
			LogError("Ayarlar yeni sürüme taşınamadı", ex);
		}
	}

	internal static void LogError(string message, Exception ex)
	{
		WriteCrashLog(new Exception(message, ex));
	}

	private static string WriteCrashLog(Exception ex)
	{
		string text = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") + "\r\n" + ex;
		try
		{
			string dir = System.IO.Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Fatih Kalem");
			System.IO.Directory.CreateDirectory(dir);
			string path = System.IO.Path.Combine(dir, "hata.log");
			// Günlük sınırsız büyümesin (sürekli açık tahtalar).
			if (System.IO.File.Exists(path) && new System.IO.FileInfo(path).Length > 1024 * 1024)
			{
				System.IO.File.Delete(path);
			}
			System.IO.File.AppendAllText(path, text + "\r\n\r\n");
			return path;
		}
		catch (Exception)
		{
			return "(günlük dosyası yazılamadı)";
		}
	}
}
